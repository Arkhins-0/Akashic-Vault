using System.Text.Json.Nodes;
using Akashic.Engine;
using Akashic.Ui;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;

namespace Akashic.Pages;

/// <summary>The look, the locks, the account the vault syncs with, and what this build is.</summary>
public sealed class SettingsView : View
{
    private readonly Grid _host = new();
    private JsonObject _s = new();
    private JsonObject _sync = new();
    private TextBlock? _resend;
    private long _resendAt;

    public SettingsView(MainWindow w) : base(w)
    {
        var (pane, inside, _) = Pane("Settings", "", false);
        SetRow(_host, 1);
        inside.Children.Add(_host);
        Children.Add(pane);
    }

    public override async Task Load()
    {
        try
        {
            _s = await Ask("settings") as JsonObject ?? new JsonObject();
            _sync = await Ask("sync") as JsonObject ?? new JsonObject();
        }
        catch (EngineException e) { _host.Children.Clear(); _host.Children.Add(Note(e.Message)); return; }
        Draw();
    }

    public override void OnEvent(string ev) { if (ev is "sync" or "vault") _ = Load(); }

    /// <summary>Counts down to when the verification email can be sent again.</summary>
    public override void Tick()
    {
        if (_resend == null) return;
        var left = (_resendAt - DateTimeOffset.UtcNow.ToUnixTimeMilliseconds()) / 1000;
        _resend.Text = left > 0 ? $"Send again in {left} s" : "Send again";
    }

    private string S(string k) => _s[k]?.GetValue<string>() ?? "";
    private bool B(string k) => _s[k]?.GetValue<bool>() == true;
    private int I(string k) => _s[k]?.GetValue<int>() ?? 0;

    /// <summary>Changes settings; a change to the look redraws the window in it.</summary>
    private async Task Set(object change, bool look)
    {
        try
        {
            var status = await Ask("setSettings", change) as JsonObject;
            if (look) W.Themed(status); else await Load();
        }
        catch (EngineException e) { W.Say(e.Message); }
    }

    private void Draw()
    {
        _resend = null;
        _host.Children.Clear();
        var cols = new Grid { ColumnSpacing = 12, Padding = new Thickness(8, 0, 8, 16), MaxWidth = 1100, HorizontalAlignment = HorizontalAlignment.Left };
        cols.ColumnDefinitions.Add(new ColumnDefinition());
        cols.ColumnDefinitions.Add(new ColumnDefinition());
        var left = new StackPanel { Spacing = 12 };
        var right = new StackPanel { Spacing = 12 };
        left.Children.Add(Look());
        left.Children.Add(About());
        right.Children.Add(Sync());
        right.Children.Add(Security());
        SetColumn(right, 1);
        cols.Children.Add(left);
        cols.Children.Add(right);
        _host.Children.Add(new ScrollViewer { Content = cols, VerticalScrollBarVisibility = ScrollBarVisibility.Auto });
    }

    // ---- pieces ----

    private static Border Section(string title, string kind, string glyph, params UIElement[] rows)
    {
        var s = new StackPanel { Spacing = 6 };
        var head = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 10, Margin = new Thickness(2, 0, 0, 8) };
        head.Children.Add(Kit.Tile(glyph, Kit.Solid(kind), 30));
        head.Children.Add(Kit.T(title, 15, Kit.Heavy));
        s.Children.Add(head);
        foreach (var r in rows) s.Children.Add(r);
        return Kit.Card(s, 16);
    }

    /// <summary>A setting as one floating row: its name, what it is now, and at the right the way to change it.</summary>
    private static FrameworkElement Line(string title, string detail, UIElement? right = null, Action? click = null)
    {
        var g = new Grid { ColumnSpacing = 12, MinHeight = 34 };
        g.ColumnDefinitions.Add(new ColumnDefinition());
        g.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        var names = new StackPanel { VerticalAlignment = VerticalAlignment.Center };
        names.Children.Add(Kit.T(title, 13.5, Kit.Semi));
        if (detail.Length > 0) names.Children.Add(Kit.T(detail, 12, null, Kit.Muted, wrap: true));
        g.Children.Add(names);
        right ??= click != null ? Kit.Icon(Kit.G.Chevron, 12, Kit.Faint) : null;
        if (right is FrameworkElement r) { r.VerticalAlignment = VerticalAlignment.Center; SetColumn(r, 1); g.Children.Add(r); }
        if (click == null) return new Border { Child = g, Padding = new Thickness(14, 8, 12, 8), CornerRadius = new CornerRadius(14), Background = Kit.Glass2 };
        var b = new Button
        {
            Content = g, Padding = new Thickness(14, 8, 12, 8), CornerRadius = new CornerRadius(14), Background = Kit.Glass2, BorderThickness = new Thickness(0),
            HorizontalAlignment = HorizontalAlignment.Stretch, HorizontalContentAlignment = HorizontalAlignment.Stretch,
        };
        Microsoft.UI.Xaml.Automation.AutomationProperties.SetName(b, title);
        b.Click += (_, _) => click();
        return b;
    }

    private static IEnumerable<(string, string)> Choices(JsonNode? list) =>
        (list as JsonArray)?.OfType<JsonObject>().Select(o => (o["v"]!.ToString(), o["l"]!.GetValue<string>())) ?? [];

    // ---- the look ----

    private Border Look()
    {
        // One round swatch a theme, in its accent; the chosen one wears a ring.
        var swatches = new VariableSizedWrapGrid { Orientation = Orientation.Horizontal, ItemWidth = 40, ItemHeight = 40, Margin = new Thickness(6, 0, 0, 4) };
        foreach (var t in (_s["themes"] as JsonArray)?.OfType<JsonObject>() ?? [])
        {
            var id = t["id"]!.GetValue<string>();
            var color = Kit.C((Kit.Dark ? t["dark"] : t["light"])!.GetValue<string>());
            var on = id == S("theme");
            var dot = new Border { Width = 26, Height = 26, CornerRadius = new CornerRadius(13), Background = new SolidColorBrush(color) };
            var ring = new Border
            {
                Width = 36, Height = 36, CornerRadius = new CornerRadius(18), BorderThickness = new Thickness(2), Child = dot,
                BorderBrush = on ? new SolidColorBrush(color) : new SolidColorBrush(Microsoft.UI.Colors.Transparent),
            };
            var b = new Button { Content = ring, Padding = new Thickness(0), Width = 40, Height = 40, Background = new SolidColorBrush(Microsoft.UI.Colors.Transparent), BorderThickness = new Thickness(0), CornerRadius = new CornerRadius(20) };
            var label = t["label"]?.GetValue<string>() ?? id;
            ToolTipService.SetToolTip(b, label);
            Microsoft.UI.Xaml.Automation.AutomationProperties.SetName(b, on ? label + ", chosen" : label);
            b.Click += (_, _) => _ = Set(new { theme = id }, true);
            swatches.Children.Add(b);
        }

        var sky = B("sky");
        var minute = I("skyMinute");
        var (skyRow, skySwitch) = Sheets.Toggle("Sky", sky, sky && minute >= 0 ? $"Always {minute / 60:00}:{minute % 60:00}" : null);
        skySwitch.Toggled += (_, _) => _ = Set(new { sky = skySwitch.IsOn }, true);

        var rows = new List<UIElement> { swatches, skyRow };
        if (sky)
        {
            var (clockRow, clock) = Sheets.Toggle("Follow the clock", minute < 0);
            clock.Toggled += (_, _) => _ = Set(new { skyMinute = clock.IsOn ? -1 : (int)(Sky.HourNow() * 60) }, true);
            rows.Add(clockRow);
            if (minute >= 0)
            {
                var slider = new Slider { Minimum = 0, Maximum = 1425, StepFrequency = 15, Value = minute, IsThumbToolTipEnabled = false, Margin = new Thickness(14, 0, 14, 0) };
                var hand = new SolidColorBrush(Kit.Accent);
                foreach (var k in new[] { "", "PointerOver", "Pressed" })
                {
                    slider.Resources["SliderTrackValueFill" + k] = hand;
                    slider.Resources["SliderThumbBackground" + k] = hand;
                }
                Microsoft.UI.Xaml.Automation.AutomationProperties.SetName(slider, "Time of the sky");
                // The sky moves once the hand rests, so a drag isn't cut short by the window redrawing.
                var rest = new DispatcherTimer { Interval = TimeSpan.FromMilliseconds(450) };
                rest.Tick += (_, _) => { rest.Stop(); _ = Set(new { skyMinute = (int)slider.Value }, true); };
                slider.ValueChanged += (_, _) => { rest.Stop(); rest.Start(); };
                rows.Add(slider);
            }
        }
        else
        {
            var mode = Sheets.Choice(Choices(_s["darkChoices"]), S("dark"));
            mode.Width = 170;
            mode.SelectionChanged += (_, _) => _ = Set(new { dark = Sheets.Chosen(mode) }, true);
            rows.Add(Line("Light or dark", "", mode));
            var (oledRow, oled) = Sheets.Toggle("Pure black", B("oled"));
            oled.Toggled += (_, _) => _ = Set(new { oled = oled.IsOn }, true);
            rows.Add(oledRow);
        }
        return Section("Look", "cloud", Kit.G.Palette, [.. rows]);
    }

    // ---- locks ----

    private Border Security()
    {
        var auto = Sheets.Choice(Choices(_s["autoLockChoices"]), I("autoLock").ToString());
        auto.Width = 170;
        auto.SelectionChanged += (_, _) => { if (int.TryParse(Sheets.Chosen(auto), out var v)) _ = Set(new { autoLock = v }, false); };
        var clip = Sheets.Choice(Choices(_s["clipboardChoices"]), I("clipboard").ToString());
        clip.Width = 170;
        clip.SelectionChanged += (_, _) => { if (int.TryParse(Sheets.Chosen(clip), out var v)) _ = Set(new { clipboard = v }, false); };
        return Section("Locks", "logins", Kit.G.Lock,
            Line("Lock when away", "", auto),
            Line("Clear a copied secret", "", clip),
            Line("Master password", "", null, ChangePassword),
            Line("Recovery code", "", null, NewRecoveryCode));
    }

    private void ChangePassword() => W.Sheet(close =>
    {
        var s = new StackPanel { Padding = new Thickness(22), Spacing = 10 };
        s.Children.Add(Sheets.Head("Master password", "logins", Kit.G.Lock, close));
        var current = Sheets.Secret();
        var next = Sheets.Secret();
        var again = Sheets.Secret();
        s.Children.Add(Sheets.Field("Current", current));
        s.Children.Add(Sheets.Field("New", next));
        s.Children.Add(Sheets.Field("New, again", again));
        var error = Sheets.Error();
        s.Children.Add(error);
        Button? go = null;
        go = Kit.Btn("Change", null, true, async () =>
        {
            Sheets.Say(error, "");
            if (next.Password != again.Password) { Sheets.Say(error, "The two new passwords aren't the same."); return; }
            go!.IsEnabled = false;
            try
            {
                await Ask("changePassword", new { current = current.Password, next = next.Password }, TimeSpan.FromSeconds(180));
                close();
                W.Say("Master password changed");
            }
            catch (EngineException e) { Sheets.Say(error, e.Message); go.IsEnabled = true; }
        });
        s.Children.Add(Sheets.Foot(Kit.Btn("Cancel", null, false, close), go));
        return s;
    }, 420);

    private void NewRecoveryCode() => W.Sheet(close =>
    {
        var s = new StackPanel { Padding = new Thickness(22), Spacing = 10 };
        s.Children.Add(Sheets.Head("Recovery code", "recovery", Kit.G.Recovery, close));
        // The one thing worth saying: the code in the drawer stops working.
        s.Children.Add(Kit.T("A new code replaces the old one, which stops opening the vault.", 13, null, Kit.Muted, wrap: true));
        var password = Sheets.Secret();
        var ask = Sheets.Field("Master password", password);
        s.Children.Add(ask);
        var error = Sheets.Error();
        s.Children.Add(error);
        Button? go = null;
        StackPanel? foot = null;
        go = Kit.Btn("Make a new code", null, true, async () =>
        {
            Sheets.Say(error, "");
            go!.IsEnabled = false;
            try
            {
                var code = (await Ask("newRecoveryCode", new { password = password.Password }, TimeSpan.FromSeconds(180)))?.GetValue<string>() ?? "";
                s.Children.Remove(ask);
                s.Children.Remove(foot!);
                s.Children.Add(new TextBox { Text = code, IsReadOnly = true, FontFamily = Kit.Mono, FontSize = 16, CornerRadius = new CornerRadius(10), TextWrapping = TextWrapping.Wrap });
                s.Children.Add(Sheets.Foot(Kit.Btn("Copy", Kit.G.Copy, false, () => W.CopyPlain(code, "Recovery code")), Kit.Btn("I've kept it", null, true, close)));
            }
            catch (EngineException e) { Sheets.Say(error, e.Message); go.IsEnabled = true; }
        });
        foot = Sheets.Foot(Kit.Btn("Cancel", null, false, close), go);
        s.Children.Add(foot);
        return s;
    }, 440);

    // ---- the account and sync ----

    private Border Sync()
    {
        var rows = new List<UIElement>();
        var email = _sync["email"]?.GetValue<string>() ?? "";
        switch (_sync["account"]?.GetValue<string>())
        {
            case "in":
                rows.Add(Line(email, SyncWords(), Kit.Btn("Sync now", Kit.G.Sync, false, () => _ = Account("syncNow"))));
                if (_sync["state"]?.GetValue<string>() == "other")
                {
                    // Another vault is already in this account: join it, or put this one in its place.
                    var device = _sync["device"]?.GetValue<string>() ?? "";
                    rows.Add(Line("Open the vault in this account", device.Length > 0 ? "Made on " + device : "", null, JoinCloud));
                    rows.Add(Line("Put this vault in its place", "", null, () => Sheets.Confirm(W, "Replace the vault in this account?",
                        "The vault kept in this account is deleted and this device's takes its place. The copy on your other devices stays on them.", "Replace", () => Account("dropCloud"))));
                }
                rows.Add(Line("Sign out", "", null, () => _ = Account("signOut")));
                break;
            case "unverified":
                _resendAt = DateTimeOffset.UtcNow.ToUnixTimeMilliseconds() + (_sync["resendIn"]?.GetValue<long>() ?? 0) * 1000;
                _resend = Kit.T("Send again", 12.5, Kit.Bold);
                var again = new Button { Content = _resend, Height = 32, Padding = new Thickness(12, 0, 12, 0), CornerRadius = new CornerRadius(8), Background = Kit.Glass2, BorderBrush = Kit.Line };
                again.Click += (_, _) => _ = Account("resend");
                rows.Add(Line(email, "Open the link in the email we sent, then come back", again));
                rows.Add(Line("I've opened the link", "", null, () => _ = Verified()));
                rows.Add(Line("Sign out", "", null, () => _ = Account("signOut")));
                Tick();
                break;
            case "out":
                rows.Add(Line("Sign in", "", null, () => SignIn(false)));
                rows.Add(Line("Create an account", "", null, () => SignIn(true)));
                break;
            default:
                rows.Add(Line("Sync isn't part of this build", "", null));
                break;
        }
        return Section("Sync", "sets", Kit.G.Sync, [.. rows]);
    }

    private string SyncWords() => _sync["state"]?.GetValue<string>() switch
    {
        "synced" => "Synced " + Kit.Ago(_sync["at"]?.GetValue<long>() ?? 0),
        "working" => "Syncing",
        "failed" => _sync["why"]?.GetValue<string>() ?? "Sync stopped",
        "other" => "Another vault is in this account",
        _ => "Not synced yet",
    };

    /// <summary>Something the account or sync is asked to do; its own reason shows when it can't.</summary>
    private async Task Account(string what, object? more = null)
    {
        try
        {
            if (what == "syncNow") await Ask("syncNow", null, TimeSpan.FromSeconds(120));
            else await Ask("account", more ?? new { @do = what }, TimeSpan.FromSeconds(120));
            if (what == "resend") W.Say("Email sent");
        }
        catch (EngineException e) { W.Say(e.Message); }
        await Load();
    }

    private async Task Verified()
    {
        try
        {
            var ok = (await Ask("account", new { @do = "verified" }))?.GetValue<bool>() == true;
            if (!ok) W.Say("The link hasn't been opened yet");
        }
        catch (EngineException e) { W.Say(e.Message); }
        await Load();
    }

    private void SignIn(bool create) => W.Sheet(close =>
    {
        var s = new StackPanel { Padding = new Thickness(22), Spacing = 10 };
        s.Children.Add(Sheets.Head(create ? "Create an account" : "Sign in", "sets", Kit.G.Sync, close));
        var email = Sheets.Box("you@example.com");
        var password = Sheets.Secret();
        s.Children.Add(Sheets.Field("Email", email));
        s.Children.Add(Sheets.Field("Account password", password));
        var error = Sheets.Error();
        s.Children.Add(error);
        Button? go = null;
        async void Go()
        {
            Sheets.Say(error, "");
            go!.IsEnabled = false;
            try
            {
                await Ask("account", new { @do = create ? "signUp" : "signIn", email = email.Text, password = password.Password }, TimeSpan.FromSeconds(60));
                close();
                await Load();
            }
            catch (EngineException e) { Sheets.Say(error, e.Message); go.IsEnabled = true; }
        }
        go = Kit.Btn(create ? "Create account" : "Sign in", null, true, Go);
        password.KeyDown += (_, e) => { if (e.Key == Windows.System.VirtualKey.Enter) Go(); };
        var foot = Sheets.Foot(Kit.Btn("Cancel", null, false, close), go);
        if (!create)
        {
            foot.Children.Insert(0, Kit.Btn("Forgot password", Kit.G.Mail, false, async () =>
            {
                Sheets.Say(error, "");
                try { await Ask("account", new { @do = "reset", email = email.Text }); close(); W.Say("Reset email sent to " + email.Text.Trim()); }
                catch (EngineException e) { Sheets.Say(error, e.Message); }
            }));
        }
        s.Children.Add(foot);
        return s;
    }, 420);

    private void JoinCloud() => W.Sheet(close =>
    {
        var s = new StackPanel { Padding = new Thickness(22), Spacing = 10 };
        s.Children.Add(Sheets.Head("Open the vault in this account", "sets", Kit.G.Sync, close));
        s.Children.Add(Kit.T("This device's items move into it, and its master password becomes this device's.", 13, null, Kit.Muted, wrap: true));
        var password = Sheets.Secret();
        s.Children.Add(Sheets.Field("That vault's master password", password));
        var error = Sheets.Error();
        s.Children.Add(error);
        Button? go = null;
        go = Kit.Btn("Open", null, true, async () =>
        {
            Sheets.Say(error, "");
            go!.IsEnabled = false;
            try { await Ask("account", new { @do = "joinCloud", password = password.Password }, TimeSpan.FromSeconds(180)); close(); await Load(); }
            catch (EngineException e) { Sheets.Say(error, e.Message); go.IsEnabled = true; }
        });
        s.Children.Add(Sheets.Foot(Kit.Btn("Cancel", null, false, close), go));
        return s;
    }, 440);

    // ---- what this is ----

    private Border About()
    {
        var version = S("version");
        var items = I("items");
        var bin = I("bin");
        return Section("Akashic Vault", "codes", Kit.G.Info,
            Line("Version", "", Kit.T(version, 12.5, Kit.Semi, Kit.Muted, mono: true), () => W.CopyPlain(version, "Version")),
            Line("What's new", "", null, () => _ = WhatsNew()),
            Line("In the vault", "", Kit.T(items == 1 ? "1 item" : $"{items} items", 12.5, Kit.Semi, Kit.Muted)),
            Line("Bin", "", Kit.T($"{bin}", 12.5, Kit.Semi, Kit.Muted), () => W.Open("bin")));
    }

    private async Task WhatsNew()
    {
        JsonArray releases;
        try { releases = await Ask("changelog") as JsonArray ?? []; }
        catch (EngineException e) { W.Say(e.Message); return; }
        W.Sheet(close =>
        {
            var g = new Grid { Padding = new Thickness(22, 22, 8, 0) };
            g.RowDefinitions.Add(new RowDefinition { Height = GridLength.Auto });
            g.RowDefinitions.Add(new RowDefinition());
            var head = Sheets.Head("What's new", "codes", Kit.G.Info, close);
            head.Margin = new Thickness(0, 0, 14, 14);
            g.Children.Add(head);
            var list = new StackPanel { Spacing = 8, Padding = new Thickness(0, 0, 14, 22) };
            var first = true;
            foreach (var r in releases.OfType<JsonObject>())
            {
                var row = new Grid { Margin = new Thickness(0, first ? 0 : 10, 0, 0) };
                row.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
                row.ColumnDefinitions.Add(new ColumnDefinition());
                // The newest version wears the accent; the ones before it are quiet.
                row.Children.Add(new Border
                {
                    Child = Kit.T(r["version"]?.GetValue<string>() ?? "", 12.5, Kit.Bold, first ? Kit.OnAccent : Kit.Ink), Padding = new Thickness(10, 3, 10, 4), CornerRadius = new CornerRadius(10),
                    Background = first ? new SolidColorBrush(Kit.Accent) : Kit.Glass2,
                });
                var date = Kit.T(r["date"]?.GetValue<string>() ?? "", 12, null, Kit.Muted);
                date.HorizontalAlignment = HorizontalAlignment.Right;
                SetColumn(date, 1);
                row.Children.Add(date);
                list.Children.Add(row);
                foreach (var grp in (r["groups"] as JsonArray)?.OfType<JsonObject>() ?? [])
                {
                    var title = grp["title"]?.GetValue<string>() ?? "";
                    if (title.Length > 0) list.Children.Add(Kit.T(title, 13, Kit.Bold, new SolidColorBrush(Kit.Accent)));
                    foreach (var line in (grp["lines"] as JsonArray) ?? [])
                    {
                        var l = new Grid { ColumnSpacing = 10 };
                        l.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
                        l.ColumnDefinitions.Add(new ColumnDefinition());
                        l.Children.Add(new Border { Width = 6, Height = 6, CornerRadius = new CornerRadius(3), Background = new SolidColorBrush(Kit.Accent), VerticalAlignment = VerticalAlignment.Top, Margin = new Thickness(2, 7, 0, 0) });
                        var text = Kit.T(line?.GetValue<string>() ?? "", 13, null, Kit.Ink, wrap: true);
                        SetColumn(text, 1);
                        l.Children.Add(text);
                        list.Children.Add(l);
                    }
                }
                first = false;
            }
            var scroll = new ScrollViewer { Content = list, VerticalScrollBarVisibility = ScrollBarVisibility.Auto };
            SetRow(scroll, 1);
            g.Children.Add(scroll);
            return g;
        }, 560);
    }
}
