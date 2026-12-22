using System.Text.Json.Nodes;
using Akashic.Engine;
using Akashic.Pages;
using Akashic.Ui;
using Microsoft.UI;
using Microsoft.UI.Input;
using Microsoft.UI.Windowing;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using ItemsView = Akashic.Pages.ItemsView;
using Microsoft.UI.Xaml.Input;
using Microsoft.UI.Xaml.Media;
using Windows.Graphics;
using Windows.System;

namespace Akashic;

/// <summary>
/// The window: its own title bar with search in the middle, the sidebar, and the page beside it,
/// over the sky. Everything it shows comes from the engine.
/// </summary>
public sealed class MainWindow : Window
{
    public EngineClient? Engine { get; private set; }

    private readonly string? _data;
    private readonly Grid _root = new();
    private readonly Grid _title = new() { Height = 46 };
    private readonly SkyView _sky = new();
    private bool _searchWired;
    private readonly Grid _body = new();
    private readonly StackPanel _nav = new() { Spacing = 1 };
    private Border _side = new();
    private readonly Grid _content = new();
    private readonly TextBox _search = new();
    private readonly TextBlock _sync = Kit.T("", 12, null, Kit.Muted);
    private readonly Border _bellDot = new() { Width = 7, Height = 7, CornerRadius = new CornerRadius(4), Background = new SolidColorBrush(Kit.Tint("danger")), Visibility = Visibility.Collapsed, HorizontalAlignment = HorizontalAlignment.Right, VerticalAlignment = VerticalAlignment.Top, Margin = new Thickness(0, 6, 7, 0) };
    private readonly Border _toast = new() { Visibility = Visibility.Collapsed, HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Bottom, Margin = new Thickness(0, 0, 0, 24), Padding = new Thickness(16, 10, 16, 10), CornerRadius = new CornerRadius(10) };
    private readonly Grid _sheets = new() { Visibility = Visibility.Collapsed };
    private readonly List<FrameworkElement> _passthrough = [];
    private readonly DispatcherTimer _tick = new() { Interval = TimeSpan.FromSeconds(1) };
    private View? _view;
    private JsonObject _counts = new();
    private bool _unlocked;

    public string Section { get; private set; } = "home";

    /// <summary>The sidebar, in order: its key, its name, and the group it sits under.</summary>
    public static readonly (string Key, string Label, string Group)[] Sections =
    [
        ("home", "Home", ""), ("codes", "2FA codes", ""), ("logins", "Passwords", ""), ("recovery", "Recovery codes", ""),
        ("cards", "Cards", ""), ("banks", "Bank accounts", ""), ("upi", "UPI apps", ""), ("passcodes", "Passcodes", ""),
        ("contacts", "Contacts", "People"), ("ids", "IDs", "People"), ("vehicles", "Vehicles", "People"), ("family", "Yggdrasil", "People"),
        ("projects", "Projects", "Developer"), ("sets", "Env sets", "Developer"), ("keys", "API keys", "Developer"), ("keystores", "Keystores", "Developer"),
        ("neon", "Neon", "Services"),
        ("alerts", "Alerts", "Vault"), ("bin", "Bin", "Vault"), ("settings", "Settings", "Vault"),
    ];

    public MainWindow(string? dataDir)
    {
        _data = dataDir;
        Title = "Akashic Vault";
        // Text and glass follow the sky: light on the night and dusk skies, dark on the day sky.
        Kit.Dark = Sky.DarkText(Sky.HourNow());
        ExtendsContentIntoTitleBar = true;
        AppWindow.TitleBar.PreferredHeightOption = TitleBarHeightOption.Tall;
        AppWindow.TitleBar.ButtonBackgroundColor = Colors.Transparent;
        AppWindow.TitleBar.ButtonInactiveBackgroundColor = Colors.Transparent;
        AppWindow.TitleBar.ButtonForegroundColor = Kit.Ink.Color;
        var area = DisplayArea.GetFromWindowId(AppWindow.Id, DisplayAreaFallback.Primary).WorkArea;
        var scale = 1.0;
        var w = (int)Math.Min(area.Width * 0.92, 1320 * scale);
        var h = (int)Math.Min(area.Height * 0.92, 860 * scale);
        AppWindow.MoveAndResize(new RectInt32(area.X + (area.Width - w) / 2, area.Y + (area.Height - h) / 2, w, h));
        if (AppWindow.Presenter is OverlappedPresenter op) { op.PreferredMinimumWidth = 980; op.PreferredMinimumHeight = 620; }

        _root.RequestedTheme = Kit.Dark ? ElementTheme.Dark : ElementTheme.Light;
        _root.RowDefinitions.Add(new RowDefinition { Height = GridLength.Auto });
        _root.RowDefinitions.Add(new RowDefinition { Height = new GridLength(1, GridUnitType.Star) });
        Grid.SetRowSpan(_sky, 2);
        _root.Children.Add(_sky);
        BuildTitle();
        _root.Children.Add(_title);
        Grid.SetRow(_body, 1);
        _root.Children.Add(_body);
        Grid.SetRowSpan(_sheets, 2);
        _root.Children.Add(_sheets);
        _toast.Background = Kit.B(Kit.Dark ? "#EEF0F6" : "#161A22");
        Grid.SetRowSpan(_toast, 2);
        _root.Children.Add(_toast);
        Content = _root;
        SetTitleBar(_title);
        _title.SizeChanged += (_, _) => Passthrough();

        _root.KeyboardAccelerators.Add(Accel(VirtualKey.K, () => { _search.Focus(FocusState.Keyboard); _search.SelectAll(); }));
        _root.KeyboardAccelerators.Add(Accel(VirtualKey.L, () => _ = Lock()));
        // Esc leaves a sheet.
        var esc = new KeyboardAccelerator { Key = VirtualKey.Escape };
        esc.Invoked += (_, e) => { if (_sheets.Visibility == Visibility.Visible) { e.Handled = true; CloseSheet(); } };
        _root.KeyboardAccelerators.Add(esc);
        foreach (var (i, key) in new[] { VirtualKey.Number1, VirtualKey.Number2, VirtualKey.Number3, VirtualKey.Number4, VirtualKey.Number5, VirtualKey.Number6, VirtualKey.Number7, VirtualKey.Number8, VirtualKey.Number9 }.Select((k, i) => (i, k)))
            _root.KeyboardAccelerators.Add(Accel(key, () => { if (_unlocked && i < Sections.Length) Open(Sections[i].Key); }));

        _tick.Tick += (_, _) => { _view?.Tick(); FollowSky(); };
        _tick.Start();
        AppWindow.Changed += (_, e) =>
        {
            if (!e.DidPresenterChange && !e.DidSizeChange) return;
            if (AppWindow.Presenter is OverlappedPresenter p && Engine != null)
                Engine.Call(p.State == OverlappedPresenterState.Minimized ? "away" : "back").ContinueWith(t => { });
        };
        Closed += (_, _) => Engine?.Dispose();
        _ = Start();
    }

    private static KeyboardAccelerator Accel(VirtualKey key, Action act)
    {
        var a = new KeyboardAccelerator { Key = key, Modifiers = VirtualKeyModifiers.Control };
        a.Invoked += (_, e) => { e.Handled = true; act(); };
        return a;
    }

    // ---- the engine ----

    private async Task Start()
    {
        Show(new Splash(this));
        try
        {
            Engine = await Task.Run(() => EngineClient.Start(_data));
            Engine.Changed += ev => DispatcherQueue.TryEnqueue(() => OnEvent(ev));
            Engine.Stopped += why => DispatcherQueue.TryEnqueue(() => Show(new Problem(this, why)));
            var status = await Engine.Call("status", timeout: TimeSpan.FromSeconds(90)) as JsonObject;
            ApplyTheme(status?["theme"] as JsonObject);
            _unlocked = status?["unlocked"]?.GetValue<bool>() == true;
            if (_unlocked) await Opened(); else ShowUnlock(status?["exists"]?.GetValue<bool>() != false);
        }
        catch (Exception e)
        {
            try { System.IO.File.WriteAllText(System.IO.Path.Combine(System.IO.Path.GetTempPath(), "akashic-ui-trace.txt"), e.ToString()); } catch { }
            Show(new Problem(this, e.Message));
        }
    }

    private void OnEvent(string ev)
    {
        switch (ev)
        {
            case "lock":
                _ = Engine!.Call("status").ContinueWith(t => DispatcherQueue.TryEnqueue(() =>
                {
                    var open = (t.IsCompletedSuccessfully ? t.Result as JsonObject : null)?["unlocked"]?.GetValue<bool>() == true;
                    if (open == _unlocked) return;
                    _unlocked = open;
                    if (open) _ = Opened(); else ShowUnlock(true);
                }));
                break;
            case "vault": _ = Counts(); break;
            case "alerts": _ = Counts(); break;
            case "sync": _ = SyncLine(); break;
        }
        if (_unlocked) _view?.OnEvent(ev);
    }

    public void ShowUnlock(bool exists)
    {
        _unlocked = false;
        CloseSheet();
        _search.Text = "";
        _search.IsEnabled = false;
        _body.Children.Clear();
        _view = new UnlockView(this, exists);
        _body.Children.Add(_view);
        _ = _view.Load();
    }

    /// <summary>The vault opened: the sidebar and the page that was on show.</summary>
    public async Task Opened()
    {
        _unlocked = true;
        _search.IsEnabled = true;
        _body.Children.Clear();
        _body.ColumnDefinitions.Clear();
        _body.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(236) });
        _body.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
        var list = new ScrollViewer { Content = _nav, Padding = new Thickness(4, 6, 4, 8), VerticalScrollBarVisibility = ScrollBarVisibility.Auto };
        // A light pane of glass under the list: its words stay readable where the sky is bright near the horizon.
        _side.Child = null;
        _side = new Border { Child = list, Margin = new Thickness(6, 0, 6, 12), CornerRadius = new CornerRadius(18), Background = SideGlass() };
        _body.Children.Add(_side);
        Grid.SetColumn(_content, 1);
        _content.Margin = new Thickness(0, 0, 12, 12);
        _body.Children.Add(_content);
        await Counts();
        await SyncLine();
        Open(Section);
    }

    public async Task Lock()
    {
        if (Engine == null || !_unlocked) return;
        try { await Engine.Call("lock"); } catch (EngineException) { }
        ShowUnlock(true);
    }

    // ---- navigation ----

    public void Open(string section, string? select = null)
    {
        Section = section;
        DrawNav();
        View view = section switch
        {
            "home" => new HomeView(this),
            "codes" => new CodesView(this),
            "projects" => new ProjectsView(this, select),
            "neon" => new NeonView(this),
            "alerts" => new AlertsView(this),
            "family" => new FamilyView(this, select),
            "bin" => new BinView(this),
            "settings" => new SettingsView(this),
            _ => new ItemsView(this, section, Sections.First(s => s.Key == section).Label, select),
        };
        Show(view);
    }

    private void Show(View view)
    {
        _view = view;
        if (!_unlocked) { _body.Children.Clear(); _body.ColumnDefinitions.Clear(); _body.Children.Add(view); }
        else { _content.Children.Clear(); _content.Children.Add(view); }
        _ = view.Load();
    }

    /// <summary>Shows the results of a search over every kind.</summary>
    private void Search(string q)
    {
        if (!_unlocked) return;
        if (string.IsNullOrWhiteSpace(q)) { Open(Section); return; }
        Show(new ItemsView(this, "search", "Results", null, q));
    }

    private async Task Counts()
    {
        if (Engine == null || !_unlocked) return;
        try { _counts = await Engine.Call("counts") as JsonObject ?? new JsonObject(); } catch (EngineException) { }
        _bellDot.Visibility = (_counts["unread"]?.GetValue<int>() ?? 0) > 0 ? Visibility.Visible : Visibility.Collapsed;
        DrawNav();
    }

    private async Task SyncLine()
    {
        if (Engine == null || !_unlocked) return;
        try
        {
            var s = await Engine.Call("sync") as JsonObject;
            var signed = s?["signedIn"]?.GetValue<bool>() == true;
            _sync.Text = !signed ? "Sync is off" : s?["state"]?.GetValue<string>() switch
            {
                "synced" => "Synced " + Kit.Ago(s["at"]?.GetValue<long>() ?? 0),
                "working" => "Syncing…",
                "failed" => "Sync stopped",
                _ => "Sync",
            };
        }
        catch (EngineException) { }
    }

    private void DrawNav()
    {
        _nav.Children.Clear();
        var group = "";
        foreach (var (key, label, g) in Sections)
        {
            if (g != group)
            {
                group = g;
                var caps = Kit.Caps(g);
                caps.Margin = new Thickness(10, 16, 0, 5);
                _nav.Children.Add(caps);
            }
            var on = key == Section && _search.Text.Length == 0;
            var row = new Grid { Height = 32, Padding = new Thickness(10, 0, 10, 0) };
            row.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
            row.ColumnDefinitions.Add(new ColumnDefinition());
            row.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
            row.Children.Add(Kit.Icon(Kit.Glyph(key), 15, new SolidColorBrush(on ? Kit.Accent : Kit.Tint(key))));
            var name = Kit.T(label, 13, on ? Kit.Bold : null);
            name.Margin = new Thickness(11, 0, 0, 0);
            Grid.SetColumn(name, 1);
            row.Children.Add(name);
            var n = key == "alerts" ? _counts["unread"]?.GetValue<int>() ?? 0 : _counts[key]?.GetValue<int>() ?? 0;
            if (n > 0)
            {
                UIElement badge = key == "alerts"
                    ? new Border { Background = new SolidColorBrush(Kit.Tint("danger")), CornerRadius = new CornerRadius(8), Padding = new Thickness(6, 0, 6, 1), Child = Kit.T($"{n}", 10.5, Kit.Bold, Kit.B("#FFFFFF")) }
                    : Kit.T($"{n}", 11.5, Kit.Semi, Kit.Faint);
                Grid.SetColumn((FrameworkElement)badge, 2);
                row.Children.Add(badge);
            }
            var b = new Button
            {
                Content = row, HorizontalAlignment = HorizontalAlignment.Stretch, HorizontalContentAlignment = HorizontalAlignment.Stretch, Padding = new Thickness(0),
                Background = on ? Kit.Glass : new SolidColorBrush(Colors.Transparent), BorderThickness = new Thickness(0), CornerRadius = new CornerRadius(8),
            };
            Microsoft.UI.Xaml.Automation.AutomationProperties.SetName(b, n > 0 ? $"{label}, {n}" : label);
            var k = key;
            b.Click += (_, _) => { _search.Text = ""; Open(k); };
            if (on)
            {
                var holder = new Grid();
                holder.Children.Add(b);
                holder.Children.Add(new Border { Width = 3, Height = 14, CornerRadius = new CornerRadius(2), Background = new SolidColorBrush(Kit.Accent), HorizontalAlignment = HorizontalAlignment.Left, VerticalAlignment = VerticalAlignment.Center });
                _nav.Children.Add(holder);
            }
            else _nav.Children.Add(b);
        }
    }

    // ---- the title bar ----

    private bool _skyOn = true;
    private string _darkSetting = "SYSTEM";
    private bool _oled;

    /// <summary>The look the user picked on any device: its accent, the sky on or off (or held at one hour), light, dark or OLED.</summary>
    private void ApplyTheme(JsonObject? t)
    {
        if (t == null) return;
        Kit.AccentDarkHex = t["accentDark"]?.GetValue<string>() ?? Kit.AccentDarkHex;
        Kit.OnAccentDarkHex = t["onAccentDark"]?.GetValue<string>() ?? Kit.OnAccentDarkHex;
        Kit.AccentLightHex = t["accentLight"]?.GetValue<string>() ?? Kit.AccentLightHex;
        Kit.OnAccentLightHex = t["onAccentLight"]?.GetValue<string>() ?? Kit.OnAccentLightHex;
        _skyOn = t["sky"]?.GetValue<bool>() != false;
        _darkSetting = t["dark"]?.GetValue<string>() ?? "SYSTEM";
        _oled = t["oled"]?.GetValue<bool>() == true;
        var minute = t["skyMinute"]?.GetValue<int>() ?? -1;
        _sky.FixedMinute = minute >= 0 ? minute : null;
        _sky.Visibility = _skyOn ? Visibility.Visible : Visibility.Collapsed;
        Kit.Dark = DarkNow();
        Restyle(reopen: _unlocked);
    }

    /// <summary>Over the sky, text follows the sky; with the sky off, the user's light or dark (or Windows' own).</summary>
    private bool DarkNow() => _skyOn ? Sky.DarkText(_sky.Hour) : _darkSetting switch
    {
        "DARK" => true,
        "LIGHT" => false,
        _ => Application.Current.RequestedTheme == ApplicationTheme.Dark,
    };

    /// <summary>At dusk and dawn the sky crosses over: text and glass flip with it and the window redraws.</summary>
    private void FollowSky()
    {
        var dark = DarkNow();
        if (dark == Kit.Dark || !_unlocked) return;
        Kit.Dark = dark;
        Restyle(reopen: true);
    }

    /// <summary>The sidebar's glass over the sky, in the sky's own light or dark; nothing with the sky off.</summary>
    private Brush? SideGlass() => _skyOn ? Kit.B(Kit.Dark ? "#59141A30" : "#52FFFFFF") : null;

    private void Restyle(bool reopen)
    {
        var dark = Kit.Dark;
        CloseSheet();
        _root.RequestedTheme = dark ? ElementTheme.Dark : ElementTheme.Light;
        AppWindow.TitleBar.ButtonForegroundColor = Kit.Ink.Color;
        _toast.Background = Kit.B(dark ? "#EEF0F6" : "#161A22");
        // With the sky off: the page's own colour, pure black for OLED.
        _root.Background = _skyOn ? null : Kit.B(dark ? (_oled ? "#000000" : "#121318") : "#F4F0F8");
        _side.Background = SideGlass();
        var query = _search.Text;
        var enabled = _search.IsEnabled;
        BuildTitle();
        _search.Text = query;
        _search.IsEnabled = enabled;
        if (reopen) { DrawNav(); Open(Section); }
    }

    private void BuildTitle()
    {
        foreach (var c in _title.Children.ToList()) if (c is Panel p && !ReferenceEquals(c, _search)) Empty(p);
        _title.Children.Clear();
        _title.ColumnDefinitions.Clear();
        _passthrough.Clear();
        _title.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(236) });
        _title.ColumnDefinitions.Add(new ColumnDefinition());
        _title.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        _title.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(150) });

        var brand = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 10, Margin = new Thickness(16, 0, 0, 0), VerticalAlignment = VerticalAlignment.Center };
        // The app's own "Keyhole A" icon, the same picture as on the phone and the website.
        var logo = new Image { Width = 24, Height = 24, Source = new Microsoft.UI.Xaml.Media.Imaging.BitmapImage(new Uri("ms-appx:///Assets/icon.png")) };
        brand.Children.Add(logo);
        brand.Children.Add(Kit.T("Akashic Vault", 13, Kit.Bold));
        _title.Children.Add(brand);

        _search.PlaceholderText = "Search everything   (Ctrl K)";
        _search.Width = 460;
        _search.Height = 32;
        _search.HorizontalAlignment = HorizontalAlignment.Center;
        _search.VerticalAlignment = VerticalAlignment.Center;
        _search.CornerRadius = new CornerRadius(8);
        _search.FontFamily = Kit.Font;
        _search.IsEnabled = false;
        if (!_searchWired)
        {
            _searchWired = true;
            var debounce = new DispatcherTimer { Interval = TimeSpan.FromMilliseconds(220) };
            debounce.Tick += (_, _) => { debounce.Stop(); Search(_search.Text); };
            _search.TextChanged += (_, _) => { debounce.Stop(); debounce.Start(); };
            _search.KeyDown += (_, e) => { if (e.Key == VirtualKey.Escape) { _search.Text = ""; Search(""); } };
        }
        Grid.SetColumn(_search, 1);
        _title.Children.Add(_search);
        _passthrough.Add(_search);

        var right = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 2, VerticalAlignment = VerticalAlignment.Center };
        Detach(_sync);
        Detach(_bellDot);
        right.Children.Add(_sync);
        _sync.Margin = new Thickness(0, 0, 10, 0);
        // Made once, before the theme is known: its colour follows each restyle.
        _sync.Foreground = Kit.Muted;
        var bell = new Grid();
        bell.Children.Add(Kit.IconBtn(Kit.G.Bell, "Alerts", () => { if (_unlocked) { _search.Text = ""; Open("alerts"); } }, 34));
        bell.Children.Add(_bellDot);
        _bellDot.IsHitTestVisible = false;
        right.Children.Add(bell);
        right.Children.Add(Kit.IconBtn(Kit.G.Lock, "Lock (Ctrl L)", () => _ = Lock(), 34));
        Grid.SetColumn(right, 2);
        _title.Children.Add(right);
        _passthrough.Add(right);
    }

    /// <summary>A kept element leaves the panel it sat in, so a rebuilt title can hold it again.</summary>
    private static void Detach(FrameworkElement e) { if ((e.Parent ?? VisualTreeHelper.GetParent(e)) is Panel p) p.Children.Remove(e); }

    /// <summary>Empties a panel and every panel inside it, so the elements the window keeps are free to sit somewhere new.</summary>
    private static void Empty(Panel p)
    {
        foreach (var c in p.Children.ToList()) if (c is Panel inner) Empty(inner);
        p.Children.Clear();
    }

    /// <summary>The search box and buttons in the title bar take clicks; the rest of it drags the window.</summary>
    private void Passthrough()
    {
        try
        {
            var scale = _root.XamlRoot?.RasterizationScale ?? 1;
            var rects = _passthrough.Where(e => e.ActualWidth > 0).Select(e =>
            {
                var r = e.TransformToVisual(null).TransformBounds(new Windows.Foundation.Rect(0, 0, e.ActualWidth, e.ActualHeight));
                return new RectInt32((int)(r.X * scale), (int)(r.Y * scale), (int)(r.Width * scale), (int)(r.Height * scale));
            }).ToArray();
            InputNonClientPointerSource.GetForWindowId(AppWindow.Id).SetRegionRects(NonClientRegionKind.Passthrough, rects);
        }
        catch (Exception) { }
    }

    private DispatcherTimer? _toastTimer;

    /// <summary>A short line at the foot of the window: "Password copied · clears in 30 s". With an action, a way to take it back.</summary>
    public void Say(string text, string? action = null, Action? act = null)
    {
        var ink = Kit.B(Kit.Dark ? "#0B0E16" : "#FFFFFF");
        var row = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 14 };
        row.Children.Add(Kit.T(text, 13, Kit.Semi, ink));
        if (action != null && act != null)
        {
            var b = new Button
            {
                Content = Kit.T(action, 13, Kit.Bold, new SolidColorBrush(Kit.C(Kit.Dark ? Kit.AccentLightHex : Kit.AccentDarkHex))), Padding = new Thickness(8, 2, 8, 3), Margin = new Thickness(0, -3, -8, -3),
                Background = new SolidColorBrush(Colors.Transparent), BorderThickness = new Thickness(0), CornerRadius = new CornerRadius(6),
            };
            Microsoft.UI.Xaml.Automation.AutomationProperties.SetName(b, action);
            b.Click += (_, _) => { _toast.Visibility = Visibility.Collapsed; act(); };
            row.Children.Add(b);
        }
        _toast.Child = row;
        _toast.Visibility = Visibility.Visible;
        _toastTimer?.Stop();
        var t = _toastTimer = new DispatcherTimer { Interval = TimeSpan.FromSeconds(action != null ? 7 : 2.6) };
        t.Tick += (_, _) => { t.Stop(); if (ReferenceEquals(t, _toastTimer)) _toast.Visibility = Visibility.Collapsed; };
        t.Start();
    }

    // ---- sheets ----

    /// <summary>
    /// Something asked or shown over the page: a sheet that rises from the foot of the window, firm
    /// where the page behind is glass. A click beside it, or Esc, leaves it.
    /// </summary>
    public void Sheet(Func<Action, UIElement> build, double width = 480)
    {
        CloseSheet();
        var scrim = new Border { Background = Kit.B("#70000000") };
        scrim.Tapped += (_, _) => CloseSheet();
        var panel = new Border
        {
            Width = Math.Max(320, Math.Min(width, _root.ActualWidth - 48)), MaxHeight = Math.Max(260, _root.ActualHeight - 64),
            HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Bottom, CornerRadius = new CornerRadius(24, 24, 0, 0),
            Background = Kit.B(Kit.Dark ? (_oled && !_skyOn ? "#0C0D12" : "#1A1F33") : "#FBFAFE"), BorderBrush = Kit.Line, BorderThickness = new Thickness(1, 1, 1, 0),
            Transitions = [new Microsoft.UI.Xaml.Media.Animation.EdgeUIThemeTransition { Edge = Microsoft.UI.Xaml.Controls.Primitives.EdgeTransitionLocation.Bottom }],
        };
        panel.Child = build(CloseSheet);
        _sheets.Children.Add(scrim);
        _sheets.Children.Add(panel);
        _sheets.Visibility = Visibility.Visible;
    }

    public void CloseSheet()
    {
        _sheets.Children.Clear();
        _sheets.Visibility = Visibility.Collapsed;
    }

    /// <summary>The look changed in Settings: the engine's status says what it is now.</summary>
    public void Themed(JsonObject? status) => ApplyTheme(status?["theme"] as JsonObject);

    /// <summary>The sidebar's counts, after something this window did.</summary>
    public Task Recount() => Counts();

    /// <summary>Copies a secret from the engine, which clears the clipboard after the app's time.</summary>
    public async Task Copy(string kind, string id, string field, string label)
    {
        if (Engine == null) return;
        try
        {
            var seconds = (await Engine.Call("copy", new { kind, id, k = field }))?.GetValue<int>() ?? 0;
            Say(seconds > 0 ? $"{label} copied · clears in {(seconds < 60 ? seconds + " s" : seconds / 60 + " min")}" : $"{label} copied");
        }
        catch (EngineException e) { Say(e.Message); }
    }

    /// <summary>Copies plain text that isn't a secret: a username, a website.</summary>
    public void CopyPlain(string text, string label)
    {
        var dp = new Windows.ApplicationModel.DataTransfer.DataPackage();
        dp.SetText(text);
        Windows.ApplicationModel.DataTransfer.Clipboard.SetContent(dp);
        Say(label + " copied");
    }
}
