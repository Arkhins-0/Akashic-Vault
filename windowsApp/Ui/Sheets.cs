using Akashic.Engine;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;

namespace Akashic.Ui;

/// <summary>
/// What goes in a sheet (the panel that rises from the foot of the window): its heading, boxes to
/// type in, and a question with one answer. Nothing here opens in the middle of the window.
/// </summary>
public static class Sheets
{
    /// <summary>A sheet's heading: the tile of its kind, what it is, and a way out.</summary>
    public static Grid Head(string title, string kind, string glyph, Action close, string? sub = null)
    {
        var g = new Grid { ColumnSpacing = 12, Margin = new Thickness(0, 0, 0, 14) };
        g.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        g.ColumnDefinitions.Add(new ColumnDefinition());
        g.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        g.Children.Add(Kit.Tile(glyph, Kit.Solid(kind), 40));
        var names = new StackPanel { VerticalAlignment = VerticalAlignment.Center };
        var t = Kit.T(title, 20, Kit.Heavy);
        t.CharacterSpacing = -20;
        names.Children.Add(t);
        if (!string.IsNullOrEmpty(sub)) names.Children.Add(Kit.T(sub, 12.5, null, Kit.Muted));
        Grid.SetColumn(names, 1);
        g.Children.Add(names);
        var x = Kit.IconBtn(Kit.G.Close, "Close", close, 34);
        Grid.SetColumn(x, 2);
        g.Children.Add(x);
        return g;
    }

    public static TextBox Box(string placeholder = "", string value = "", bool mono = false) => new()
    {
        PlaceholderText = placeholder, Text = value, MinHeight = 36, CornerRadius = new CornerRadius(10), FontSize = 13.5,
        FontFamily = mono ? Kit.Mono : Kit.Font, VerticalContentAlignment = VerticalAlignment.Center,
    };

    public static PasswordBox Secret(string placeholder = "", string value = "") => new()
    {
        PlaceholderText = placeholder, Password = value, MinHeight = 36, CornerRadius = new CornerRadius(10), FontSize = 13.5,
        PasswordRevealMode = PasswordRevealMode.Peek,
    };

    public static ComboBox Choice(IEnumerable<(string Value, string Label)> options, string chosen)
    {
        var c = new ComboBox { MinHeight = 36, CornerRadius = new CornerRadius(10), HorizontalAlignment = HorizontalAlignment.Stretch, FontFamily = Kit.Font, FontSize = 13.5 };
        foreach (var (v, l) in options) c.Items.Add(new ComboBoxItem { Content = l, Tag = v, FontFamily = Kit.Font });
        c.SelectedItem = c.Items.OfType<ComboBoxItem>().FirstOrDefault(i => (string)i.Tag == chosen) ?? c.Items.OfType<ComboBoxItem>().FirstOrDefault();
        return c;
    }

    public static string Chosen(ComboBox c) => (c.SelectedItem as ComboBoxItem)?.Tag as string ?? "";

    /// <summary>A box with its name over it.</summary>
    public static StackPanel Field(string label, UIElement control)
    {
        var s = new StackPanel { Spacing = 5 };
        if (label.Length > 0) s.Children.Add(Kit.T(label, 11.5, Kit.Semi, Kit.Muted));
        s.Children.Add(control);
        if (control is FrameworkElement f) Microsoft.UI.Xaml.Automation.AutomationProperties.SetName(f, label);
        return s;
    }

    /// <summary>A switch with its name beside it, as one floating row.</summary>
    public static (Border Row, ToggleSwitch Switch) Toggle(string label, bool on, string? detail = null)
    {
        var g = new Grid { ColumnSpacing = 12 };
        g.ColumnDefinitions.Add(new ColumnDefinition());
        g.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        var names = new StackPanel { VerticalAlignment = VerticalAlignment.Center };
        names.Children.Add(Kit.T(label, 13.5, Kit.Semi));
        if (!string.IsNullOrEmpty(detail)) names.Children.Add(Kit.T(detail, 12, null, Kit.Muted, wrap: true));
        g.Children.Add(names);
        var sw = new ToggleSwitch { IsOn = on, OnContent = "", OffContent = "", MinWidth = 0, Margin = new Thickness(0, -4, -8, -4) };
        // On is the theme's accent, not Windows' own blue.
        var fill = new SolidColorBrush(Kit.Accent);
        foreach (var k in new[] { "", "PointerOver", "Pressed" })
        {
            sw.Resources["ToggleSwitchFillOn" + k] = fill;
            sw.Resources["ToggleSwitchStrokeOn" + k] = fill;
            sw.Resources["ToggleSwitchKnobFillOn" + k] = Kit.OnAccent;
        }
        Microsoft.UI.Xaml.Automation.AutomationProperties.SetName(sw, label);
        Grid.SetColumn(sw, 1);
        g.Children.Add(sw);
        return (new Border { Child = g, Padding = new Thickness(14, 8, 12, 8), CornerRadius = new CornerRadius(14), Background = Kit.Glass2 }, sw);
    }

    /// <summary>The button for something that can't be taken back: red, never the accent.</summary>
    public static Button Danger(string text, Action click)
    {
        var b = new Button
        {
            Content = Kit.T(text, 12.5, Kit.Bold, Kit.B("#FFFFFF")), Height = 32, Padding = new Thickness(14, 0, 14, 0), CornerRadius = new CornerRadius(8),
            Background = new SolidColorBrush(Kit.Solid("danger")), BorderThickness = new Thickness(0),
        };
        Microsoft.UI.Xaml.Automation.AutomationProperties.SetName(b, text);
        b.Click += (_, _) => click();
        return b;
    }

    /// <summary>Where a sheet says why something didn't work: red, and gone while there's nothing to say.</summary>
    public static TextBlock Error()
    {
        var t = Kit.T("", 12.5, Kit.Semi, new SolidColorBrush(Kit.Tint("danger")), wrap: true);
        t.Visibility = Visibility.Collapsed;
        return t;
    }

    public static void Say(TextBlock error, string text)
    {
        error.Text = text;
        error.Visibility = text.Length > 0 ? Visibility.Visible : Visibility.Collapsed;
    }

    /// <summary>The foot of a sheet: its buttons, at the right.</summary>
    public static StackPanel Foot(params UIElement[] buttons)
    {
        var s = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8, HorizontalAlignment = HorizontalAlignment.Right, Margin = new Thickness(0, 16, 0, 0) };
        foreach (var b in buttons) s.Children.Add(b);
        return s;
    }

    /// <summary>A question with one answer: what will happen, and the button that does it.</summary>
    public static void Confirm(MainWindow w, string title, string body, string yes, Func<Task> act, bool danger = true, string kind = "danger", string? glyph = null)
    {
        w.Sheet(close =>
        {
            var s = new StackPanel { Padding = new Thickness(22) };
            s.Children.Add(Head(title, kind, glyph ?? Kit.G.Warning, close));
            if (body.Length > 0) s.Children.Add(Kit.T(body, 13.5, null, Kit.Ink, wrap: true));
            var error = Error();
            error.Margin = new Thickness(0, 10, 0, 0);
            s.Children.Add(error);
            if (yes.Length == 0) { s.Children.Add(Foot(Kit.Btn("Close", null, false, close))); return s; }
            Button? go = null;
            async void Go()
            {
                go!.IsEnabled = false;
                try { await act(); close(); }
                catch (EngineException e) { Say(error, e.Message); go.IsEnabled = true; }
            }
            go = danger ? Danger(yes, Go) : Kit.Btn(yes, null, true, Go);
            s.Children.Add(Foot(Kit.Btn("Cancel", null, false, close), go));
            return s;
        }, 440);
    }
}
