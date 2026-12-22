using System.Text.Json.Nodes;
using Akashic.Engine;
using Akashic.Ui;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;

namespace Akashic.Pages;

/// <summary>A page of the window. It loads from the engine and hears what changed.</summary>
public abstract class View : Grid
{
    protected readonly MainWindow W;

    protected View(MainWindow w) { W = w; }

    public virtual Task Load() => Task.CompletedTask;

    /// <summary>"vault", "alerts", "sync" or "lock".</summary>
    public virtual void OnEvent(string ev) { }

    /// <summary>Once a second, for codes and their timers.</summary>
    public virtual void Tick() { }

    protected async Task<JsonNode?> Ask(string method, object? args = null, TimeSpan? timeout = null)
    {
        if (W.Engine == null) return null;
        return await W.Engine.Call(method, args, timeout);
    }

    /// <summary>A glass pane that fills its space, with a header of a title, a quiet line and actions.</summary>
    protected static (Border Pane, Grid Inside, TextBlock Sub) Pane(string title, string? sub, params UIElement[] actions) => Pane(title, sub, true, actions);

    /// <summary>A pane; with glass off, its rows float straight on the sky.</summary>
    protected static (Border Pane, Grid Inside, TextBlock Sub) Pane(string title, string? sub, bool glass, params UIElement[] actions)
    {
        var inside = new Grid();
        inside.RowDefinitions.Add(new RowDefinition { Height = GridLength.Auto });
        inside.RowDefinitions.Add(new RowDefinition { Height = new GridLength(1, GridUnitType.Star) });
        var head = new Grid { Padding = new Thickness(18, 16, 14, 10) };
        head.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        head.ColumnDefinitions.Add(new ColumnDefinition());
        head.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        var names = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 10, VerticalAlignment = VerticalAlignment.Center };
        names.Children.Add(Kit.T(title, 20, Kit.Heavy));
        var subText = Kit.T(sub ?? "", 12.5, null, Kit.Muted);
        subText.Margin = new Thickness(0, 4, 0, 0);
        names.Children.Add(subText);
        head.Children.Add(names);
        var acts = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 6 };
        foreach (var a in actions) acts.Children.Add(a);
        SetColumn(acts, 2);
        head.Children.Add(acts);
        inside.Children.Add(head);
        var pane = Kit.Card(inside, 0);
        if (!glass) { pane.Background = null; head.Padding = new Thickness(8, 6, 8, 12); }
        return (pane, inside, subText);
    }

    protected static UIElement Empty(string glyph, string kind, string line)
    {
        var s = new StackPanel { Spacing = 12, HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Center };
        var t = Kit.Tile(glyph, Kit.Solid(kind), 52);
        t.HorizontalAlignment = HorizontalAlignment.Center;
        s.Children.Add(t);
        var l = Kit.T(line, 13, Kit.Semi, Kit.Muted);
        l.HorizontalAlignment = HorizontalAlignment.Center;
        s.Children.Add(l);
        return s;
    }

    protected static UIElement Busy() => new ProgressRing { IsActive = true, Width = 28, Height = 28, Foreground = new Microsoft.UI.Xaml.Media.SolidColorBrush(Kit.Accent), HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Center };

    /// <summary>A problem in red, with its real reason.</summary>
    protected static UIElement Note(string text, string kind = "danger")
    {
        var row = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 10 };
        row.Children.Add(Kit.Icon(Kit.G.Warning, 15, new Microsoft.UI.Xaml.Media.SolidColorBrush(Kit.Tint(kind))));
        row.Children.Add(Kit.T(text, 13, null, Kit.Ink, wrap: true));
        return new Border
        {
            Child = row, Padding = new Thickness(14, 10, 14, 10), CornerRadius = new CornerRadius(10), Margin = new Thickness(18, 0, 18, 10),
            Background = Kit.B(Kit.Tint(kind), 0.12), BorderBrush = Kit.B(Kit.Tint(kind), 0.5), BorderThickness = new Thickness(1),
        };
    }
}

/// <summary>While the engine starts.</summary>
public sealed class Splash : View
{
    public Splash(MainWindow w) : base(w)
    {
        var s = new StackPanel { Spacing = 14, HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Center };
        s.Children.Add(Busy());
        var t = Kit.T("Opening Akashic", 13, Kit.Semi, Kit.Muted);
        t.HorizontalAlignment = HorizontalAlignment.Center;
        s.Children.Add(t);
        Children.Add(s);
    }
}

/// <summary>The engine couldn't start or stopped: the reason, and a way to try again.</summary>
public sealed class Problem : View
{
    public Problem(MainWindow w, string why) : base(w)
    {
        var s = new StackPanel { Spacing = 12, MaxWidth = 460, HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Center };
        s.Children.Add(Kit.Tile(Kit.G.Warning, Kit.Solid("danger"), 48));
        s.Children.Add(Kit.T("Akashic couldn't open", 20, Kit.Heavy));
        s.Children.Add(Kit.T(why, 13, null, Kit.Muted, wrap: true));
        Children.Add(Kit.Card(s, 24));
        ((Border)Children[0]).HorizontalAlignment = HorizontalAlignment.Center;
        ((Border)Children[0]).VerticalAlignment = VerticalAlignment.Center;
    }
}

/// <summary>The lock screen: the password, or on a new device, a new vault.</summary>
public sealed class UnlockView : View
{
    private readonly bool _exists;
    private readonly PasswordBox _password = new() { PlaceholderText = "Password", Width = 300, Height = 36, CornerRadius = new CornerRadius(8) };
    private readonly PasswordBox _again = new() { PlaceholderText = "The same again", Width = 300, Height = 36, CornerRadius = new CornerRadius(8) };
    private readonly TextBlock _error = Kit.T("", 12.5, Kit.Semi, null, wrap: true);
    private readonly Button _go;

    public UnlockView(MainWindow w, bool exists) : base(w)
    {
        _exists = exists;
        _error.Foreground = new Microsoft.UI.Xaml.Media.SolidColorBrush(Kit.Tint("danger"));
        _go = Kit.Btn(exists ? "Unlock" : "Create vault", null, true, () => _ = Go());
        _go.Width = 300; _go.Height = 38;
        var s = new StackPanel { Spacing = 12, Width = 300 };
        var logo = Kit.Tile(Kit.G.Lock, Kit.C("#6366F1"), 64);
        logo.HorizontalAlignment = HorizontalAlignment.Center;
        s.Children.Add(logo);
        var title = Kit.T(exists ? "Akashic Vault" : "A new vault", 24, Kit.Heavy);
        title.HorizontalAlignment = HorizontalAlignment.Center;
        s.Children.Add(title);
        s.Children.Add(_password);
        if (!exists) s.Children.Add(_again);
        s.Children.Add(_error);
        s.Children.Add(_go);
        _password.KeyDown += (_, e) => { if (e.Key == Windows.System.VirtualKey.Enter) _ = Go(); };
        _again.KeyDown += (_, e) => { if (e.Key == Windows.System.VirtualKey.Enter) _ = Go(); };
        var card = Kit.Card(s, 32, 20);
        card.HorizontalAlignment = HorizontalAlignment.Center;
        card.VerticalAlignment = VerticalAlignment.Center;
        Children.Add(card);
        Loaded += (_, _) => _password.Focus(FocusState.Programmatic);
    }

    private async Task Go()
    {
        _error.Text = "";
        if (_password.Password.Length == 0) return;
        _go.IsEnabled = false;
        try
        {
            if (!_exists)
            {
                if (_password.Password != _again.Password) { _error.Text = "The two passwords aren't the same."; return; }
                if (_password.Password.Length < 8) { _error.Text = "At least 8 characters."; return; }
                var code = (await Ask("create", new { password = _password.Password }, TimeSpan.FromSeconds(90)))?.GetValue<string>() ?? "";
                await ShowRecovery(code);
                await W.Opened();
                return;
            }
            var ok = (await Ask("unlock", new { password = _password.Password }, TimeSpan.FromSeconds(90)))?.GetValue<bool>() == true;
            if (ok) await W.Opened();
            else { _error.Text = "That isn't the password."; _password.SelectAll(); }
        }
        catch (EngineException e) { _error.Text = e.Message; }
        finally { _go.IsEnabled = true; _password.Password = ""; }
    }

    private async Task ShowRecovery(string code)
    {
        var box = new StackPanel { Spacing = 10 };
        box.Children.Add(Kit.T("Your recovery code opens the vault if the password is lost. Keep it somewhere safe; it isn't shown again.", 13, null, null, wrap: true));
        box.Children.Add(new TextBox { Text = code, IsReadOnly = true, FontFamily = Kit.Mono, FontSize = 15 });
        var d = new ContentDialog { Title = "Recovery code", Content = box, PrimaryButtonText = "I've kept it", XamlRoot = XamlRoot };
        await d.ShowAsync();
    }
}
