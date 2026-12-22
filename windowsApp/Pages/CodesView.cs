using System.Text.Json.Nodes;
using Akashic.Engine;
using Akashic.Ui;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;
using Windows.Foundation;

namespace Akashic.Pages;

/// <summary>A live 2FA code as a card in its brand's colour: click to copy.</summary>
public sealed class CodeCard : Button
{
    private readonly TextBlock _code = Kit.T("", 26, Kit.Bold, Kit.B("#FFFFFF"), mono: true);
    private readonly TextBlock _next = Kit.T("", 11, null, Kit.B("#D9FFFFFF"), mono: true);
    private readonly ProgressRing _ring = new() { IsIndeterminate = false, Width = 22, Height = 22, Minimum = 0, Maximum = 30, Foreground = Kit.B("#FFFFFF"), Background = Kit.B("#40FFFFFF") };
    private string _value = "";
    public string Id { get; }

    public CodeCard(MainWindow w, JsonObject c, bool showNext, double height = 118)
    {
        Id = c["id"]!.GetValue<string>();
        var hex = c["color"]?.GetValue<string>();
        var color = string.IsNullOrEmpty(hex) ? Kit.Solid("codes") : Kit.C(hex);
        var bg = new LinearGradientBrush { StartPoint = new Point(0, 0), EndPoint = new Point(1, 1) };
        bg.GradientStops.Add(new GradientStop { Color = color, Offset = 0 });
        bg.GradientStops.Add(new GradientStop { Color = Windows.UI.Color.FromArgb(255, (byte)(color.R * 0.72), (byte)(color.G * 0.72), (byte)(color.B * 0.72)), Offset = 1 });
        Background = bg;
        BorderThickness = new Thickness(0);
        CornerRadius = new CornerRadius(20);
        // White text on a deep brand colour, dark text on a light one (Snapchat yellow), as contentOn on the phone.
        var light = (0.2126 * color.R + 0.7152 * color.G + 0.0722 * color.B) / 255 > 0.62;
        var on = light ? Kit.C("#161A22") : Kit.C("#FFFFFF");
        _code.Foreground = new SolidColorBrush(on);
        _next.Foreground = Kit.B(on, 0.85);
        _ring.Foreground = new SolidColorBrush(on);
        _ring.Background = Kit.B(on, 0.25);
        Padding = new Thickness(14, 12, 14, 10);
        HorizontalAlignment = HorizontalAlignment.Stretch;
        HorizontalContentAlignment = HorizontalAlignment.Stretch;
        VerticalContentAlignment = VerticalAlignment.Stretch;
        Height = height;
        var g = new Grid();
        // The brand's logo, large and faint in the corner, like the watermark on the phone's cards.
        var logo = c["logo"]?.GetValue<string>();
        if (!string.IsNullOrEmpty(logo))
        {
            try
            {
                if (Kit.Mark(logo, height * 0.78) is { } mark)
                {
                    mark.Fill = Kit.B(on, 0.16);
                    mark.HorizontalAlignment = HorizontalAlignment.Right; mark.VerticalAlignment = VerticalAlignment.Bottom;
                    mark.Margin = new Thickness(0, 0, -height * 0.12, -height * 0.2); mark.IsHitTestVisible = false;
                    Grid.SetRowSpan(mark, 3);
                    g.Children.Add(mark);
                }
            }
            catch (Exception) { /* a mark WinUI can't read: the card goes without it */ }
        }
        g.RowDefinitions.Add(new RowDefinition { Height = GridLength.Auto });
        g.RowDefinitions.Add(new RowDefinition { Height = GridLength.Auto });
        g.RowDefinitions.Add(new RowDefinition());
        var who = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 5, Margin = new Thickness(0, 0, 30, 0) };
        who.Children.Add(Kit.T(c["title"]!.GetValue<string>(), 12.5, Kit.Bold, new SolidColorBrush(on)));
        var acct = c["account"]?.GetValue<string>() ?? "";
        if (acct.Length > 0 && acct != c["title"]!.GetValue<string>()) who.Children.Add(Kit.T("· " + acct, 11.5, null, Kit.B(on, 0.85)));
        g.Children.Add(who);
        _ring.HorizontalAlignment = HorizontalAlignment.Right;
        _ring.VerticalAlignment = VerticalAlignment.Top;
        g.Children.Add(_ring);
        _code.Margin = new Thickness(0, 4, 0, 0);
        _code.CharacterSpacing = 120;
        Grid.SetRow(_code, 1);
        g.Children.Add(_code);
        if (showNext) { _next.VerticalAlignment = VerticalAlignment.Bottom; Grid.SetRow(_next, 2); g.Children.Add(_next); }
        Content = g;
        ToolTipService.SetToolTip(this, "Click to copy");
        Click += (_, _) => { if (_value.Length > 0) w.CopyPlain(_value, "Code"); };
        Update(c);
    }

    public void Update(JsonObject c)
    {
        _value = c["code"]?.GetValue<string>() ?? "";
        _code.Text = Kit.Code(_value);
        var next = c["next"]?.GetValue<string>();
        _next.Text = string.IsNullOrEmpty(next) ? "" : "next " + Kit.Code(next);
        var period = c["period"]?.GetValue<int>() ?? 0;
        if (period > 0) { _ring.Maximum = period; _ring.Value = c["left"]?.GetValue<int>() ?? 0; _ring.Visibility = Visibility.Visible; }
        else _ring.Visibility = Visibility.Collapsed;
    }
}

/// <summary>Every 2FA code, live, as a grid of cards.</summary>
public sealed class CodesView : View
{
    private readonly Grid _host = new();
    private readonly TextBlock _count;
    private readonly Dictionary<string, CodeCard> _cards = [];
    private readonly TextBox _filter = new() { PlaceholderText = "Filter", Width = 200, Height = 32, CornerRadius = new CornerRadius(8) };
    private JsonArray _codes = [];

    public CodesView(MainWindow w) : base(w)
    {
        var (pane, inside, count) = Pane("2FA codes", "", false, _filter, Kit.Btn("New", Kit.G.Add, true, () => Edit("")));
        _count = count;
        SetRow(_host, 1);
        inside.Children.Add(_host);
        Children.Add(pane);
        _filter.TextChanged += (_, _) => Draw();
    }

    public override async Task Load()
    {
        try { _codes = await Ask("codes") as JsonArray ?? []; }
        catch (EngineException e) { _host.Children.Clear(); _host.Children.Add(Note(e.Message)); return; }
        Draw();
    }

    public override void OnEvent(string ev) { if (ev == "vault") _ = Load(); }

    private void Draw()
    {
        _cards.Clear();
        _host.Children.Clear();
        var q = _filter.Text.Trim();
        var shown = _codes.OfType<JsonObject>().Where(c => q.Length == 0 || (c["title"]!.GetValue<string>() + " " + c["account"]!.GetValue<string>()).Contains(q, StringComparison.OrdinalIgnoreCase)).ToList();
        _count.Text = $"{_codes.Count}";
        if (shown.Count == 0) { _host.Children.Add(Empty(Kit.G.Shield, "codes", q.Length > 0 ? "No code matches" : "No codes yet")); return; }
        var grid = new VariableSizedWrapGrid { Orientation = Orientation.Horizontal, ItemWidth = 250, ItemHeight = 130, Margin = new Thickness(14, 0, 14, 14) };
        foreach (var c in shown)
        {
            var card = new CodeCard(W, c, true) { Margin = new Thickness(5), Height = 120 };
            var id = card.Id;
            var name = c["title"]!.GetValue<string>();
            var menu = new MenuFlyout();
            var edit = new MenuFlyoutItem { Text = "Edit", Icon = new FontIcon { Glyph = Kit.G.Edit, FontFamily = Kit.Icons } };
            edit.Click += (_, _) => Edit(id);
            var delete = new MenuFlyoutItem { Text = "Delete", Icon = new FontIcon { Glyph = Kit.G.Bin, FontFamily = Kit.Icons } };
            delete.Click += (_, _) => _ = Delete(id, name);
            menu.Items.Add(edit);
            menu.Items.Add(delete);
            card.ContextFlyout = menu;
            _cards[card.Id] = card;
            grid.Children.Add(card);
        }
        _host.Children.Add(new ScrollViewer { Content = grid, VerticalScrollBarVisibility = ScrollBarVisibility.Auto });
    }

    /// <summary>The form for a code, in a sheet: a new one from its setup link or key, or one to change.</summary>
    private void Edit(string id) => W.Sheet(close => new FormPane(W, "codes", id, saved =>
    {
        close();
        if (saved != null) { _ = Load(); _ = W.Recount(); }
    }), 500);

    private async Task Delete(string id, string name)
    {
        try { await Ask("delete", new { kind = "codes", ids = new[] { id } }); }
        catch (EngineException e) { W.Say(e.Message); return; }
        W.Say($"{name} moved to the bin", "Undo", async () =>
        {
            try { await Ask("restore", new { ids = new[] { id } }); }
            catch (EngineException e) { W.Say(e.Message); }
        });
    }

    public override async void Tick()
    {
        try
        {
            if (await Ask("codes") is not JsonArray now) return;
            _codes = now;
            foreach (var c in now.OfType<JsonObject>())
                if (_cards.TryGetValue(c["id"]!.GetValue<string>(), out var card)) card.Update(c);
        }
        catch (EngineException) { }
    }
}
