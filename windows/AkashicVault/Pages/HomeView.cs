using System.Text.Json.Nodes;
using Akashic.Engine;
using Akashic.Ui;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;

namespace Akashic.Pages;

/// <summary>Home: the codes now, what Akashic has to tell, the checkup, Neon's storage and what changed last.</summary>
public sealed class HomeView : View
{
    private readonly Dictionary<string, CodeCard> _cards = [];
    private readonly Grid _grid = new() { ColumnSpacing = 12, RowSpacing = 12, Margin = new Thickness(4, 0, 0, 0) };

    public HomeView(MainWindow w) : base(w)
    {
        _grid.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(5, GridUnitType.Star) });
        _grid.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(3, GridUnitType.Star) });
        _grid.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(3, GridUnitType.Star) });
        for (var i = 0; i < 3; i++) _grid.RowDefinitions.Add(new RowDefinition { Height = GridLength.Auto });
        Children.Add(new ScrollViewer { Content = _grid, VerticalScrollBarVisibility = ScrollBarVisibility.Auto });
    }

    public override async Task Load()
    {
        _grid.Children.Clear();
        var hello = new StackPanel { Margin = new Thickness(6, 4, 0, 2) };
        hello.Children.Add(Kit.T(DateTime.Now.ToString("dddd, d MMM yyyy"), 13, null, Kit.Muted));
        var h = DateTime.Now.Hour;
        hello.Children.Add(Kit.T(h < 12 ? "Good morning" : h < 17 ? "Good afternoon" : "Good evening", 30, Kit.Heavy));
        Grid.SetColumnSpan(hello, 3);
        _grid.Children.Add(hello);
        try
        {
            var codes = Ask("codes");
            var alerts = Ask("alerts");
            var checkup = Ask("checkup");
            var recent = Ask("recent");
            await Task.WhenAll(codes, alerts, checkup, recent);
            Place(Codes(codes.Result as JsonArray ?? []), 1, 0, 2);
            Place(Alerts(alerts.Result as JsonObject), 1, 2);
            Place(Checkup(checkup.Result as JsonObject), 2, 0);
            Place(Recent(recent.Result as JsonArray ?? []), 2, 2);
            var neon = await Neon();
            Place(neon, 2, 1);
        }
        catch (EngineException e) { Place(Note(e.Message), 1, 0, 3); }
    }

    private void Place(UIElement e, int row, int col, int span = 1)
    {
        SetRow((FrameworkElement)e, row); SetColumn((FrameworkElement)e, col); SetColumnSpan((FrameworkElement)e, span);
        _grid.Children.Add(e);
    }

    private static StackPanel Titled(string glyph, string kind, string title, string? action = null, Action? go = null)
    {
        var s = new StackPanel { Spacing = 10 };
        var head = new Grid();
        var left = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 6 };
        left.Children.Add(Kit.Icon(glyph, 13, new SolidColorBrush(Kit.Tint(kind))));
        left.Children.Add(Kit.T(title, 12, Kit.Bold, Kit.Muted));
        head.Children.Add(left);
        if (action != null && go != null)
        {
            var b = new HyperlinkButton { Content = Kit.T(action, 12, Kit.Bold, new SolidColorBrush(Kit.Accent)), Padding = new Thickness(4, 0, 4, 0), HorizontalAlignment = HorizontalAlignment.Right };
            b.Click += (_, _) => go();
            head.Children.Add(b);
        }
        s.Children.Add(head);
        return s;
    }

    private UIElement Codes(JsonArray codes)
    {
        var s = Titled(Kit.G.Shield, "codes", "Codes now", codes.Count > 0 ? $"All {codes.Count}" : null, () => W.Open("codes"));
        _cards.Clear();
        if (codes.Count == 0) { s.Children.Add(Kit.T("No 2FA codes yet.", 13, null, Kit.Muted)); return Kit.Card(s); }
        var g = new Grid { ColumnSpacing = 10, RowSpacing = 10 };
        for (var i = 0; i < 3; i++) g.ColumnDefinitions.Add(new ColumnDefinition());
        var list = codes.OfType<JsonObject>().Take(6).ToList();
        for (var i = 0; i < list.Count; i++)
        {
            if (i % 3 == 0) g.RowDefinitions.Add(new RowDefinition { Height = GridLength.Auto });
            var card = new CodeCard(W, list[i], false, 92);
            _cards[card.Id] = card;
            SetRow(card, i / 3); SetColumn(card, i % 3);
            g.Children.Add(card);
        }
        s.Children.Add(g);
        return Kit.Card(s);
    }

    private UIElement Alerts(JsonObject? a)
    {
        var list = (a?["list"] as JsonArray)?.OfType<JsonObject>().ToList() ?? [];
        var unread = a?["unread"]?.GetValue<int>() ?? 0;
        var s = Titled(Kit.G.Bell, "danger", "Alerts", unread > 0 ? $"{unread} new" : list.Count > 0 ? "All" : null, () => W.Open("alerts"));
        if (list.Count == 0) s.Children.Add(Kit.T("Nothing to tell.", 13, null, Kit.Muted));
        foreach (var x in list.Take(4)) s.Children.Add(AlertsView.Row(x));
        return Kit.Card(s);
    }

    private static UIElement Checkup(JsonObject? c)
    {
        var s = Titled(Kit.G.Health, "recovery", "Checkup");
        var score = c?["score"]?.GetValue<int>() ?? 0;
        var row = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 18 };
        var ring = new Grid { Width = 84, Height = 84 };
        ring.Children.Add(new ProgressRing { IsIndeterminate = false, Value = score, Maximum = 100, Width = 84, Height = 84, Foreground = new SolidColorBrush(Kit.Tint(score >= 80 ? "recovery" : score >= 50 ? "keys" : "danger")), Background = Kit.Hover });
        var n = Kit.T($"{score}", 22, Kit.Heavy);
        n.HorizontalAlignment = HorizontalAlignment.Center;
        ring.Children.Add(n);
        row.Children.Add(ring);
        var facts = new StackPanel { Spacing = 6, VerticalAlignment = VerticalAlignment.Center };
        foreach (var (k, word, one) in new[] { ("reused", "reused passwords", "reused password"), ("weak", "weak passwords", "weak password"), ("findings", "things to check", "thing to check") })
        {
            var v = c?[k]?.GetValue<int>() ?? 0;
            var line = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 5 };
            line.Children.Add(Kit.T($"{v}", 13, Kit.Heavy));
            line.Children.Add(Kit.T(v == 1 ? one : word, 12.5, null, Kit.Muted));
            facts.Children.Add(line);
        }
        row.Children.Add(facts);
        s.Children.Add(row);
        return Kit.Card(s);
    }

    private async Task<UIElement> Neon()
    {
        var s = Titled(Kit.G.Db, "neon", "Neon storage", "Neon", () => W.Open("neon"));
        try
        {
            var n = await Ask("neon", timeout: TimeSpan.FromSeconds(45)) as JsonObject;
            if (n?["signedIn"]?.GetValue<bool>() != true) { s.Children.Add(Kit.T("Neon isn't connected.", 13, null, Kit.Muted)); return Kit.Card(s); }
            var points = NeonView.Total(n);
            if (points.Count > 1) s.Children.Add(new LineChart("All projects", Kit.Tint("neon"), points, Kit.Bytes));
            else
            {
                var total = (n["projects"] as JsonArray)?.OfType<JsonObject>().Sum(p => p["storage"]?.GetValue<double>() ?? 0) ?? 0;
                s.Children.Add(Kit.T(Kit.Bytes(total), 22, Kit.Heavy));
                s.Children.Add(Kit.T("across " + ((n["projects"] as JsonArray)?.Count ?? 0) + " projects", 12.5, null, Kit.Muted));
            }
        }
        catch (EngineException e) { s.Children.Add(Kit.T(e.Message, 12.5, null, Kit.Muted, wrap: true)); }
        return Kit.Card(s);
    }

    private UIElement Recent(JsonArray recent)
    {
        var s = Titled(Kit.G.Refresh, "projects", "Changed lately");
        if (recent.Count == 0) s.Children.Add(Kit.T("Nothing yet.", 13, null, Kit.Muted));
        foreach (var r in recent.OfType<JsonObject>().Take(5))
        {
            var kind = r["kind"]!.GetValue<string>();
            var row = new Grid { ColumnSpacing = 10 };
            row.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
            row.ColumnDefinitions.Add(new ColumnDefinition());
            row.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
            row.Children.Add(Kit.NameTile(kind, r["title"]!.GetValue<string>(), r["color"]?.GetValue<string>() ?? "", 26, r["logo"]?.GetValue<string>()));
            var t = Kit.T(r["title"]!.GetValue<string>(), 13, Kit.Semi);
            SetColumn(t, 1); row.Children.Add(t);
            var when = Kit.T(Kit.Ago(r["updated"]?.GetValue<long>() ?? 0), 11.5, null, Kit.Muted);
            SetColumn(when, 2); row.Children.Add(when);
            var b = new Button { Content = row, Background = new SolidColorBrush(Microsoft.UI.Colors.Transparent), BorderThickness = new Thickness(0), HorizontalAlignment = HorizontalAlignment.Stretch, HorizontalContentAlignment = HorizontalAlignment.Stretch, Padding = new Thickness(4) };
            var id = r["id"]!.GetValue<string>();
            b.Click += (_, _) => W.Open(kind, id);
            s.Children.Add(b);
        }
        return Kit.Card(s);
    }

    public override async void Tick()
    {
        if (_cards.Count == 0) return;
        try
        {
            if (await Ask("codes") is not JsonArray now) return;
            foreach (var c in now.OfType<JsonObject>())
                if (_cards.TryGetValue(c["id"]!.GetValue<string>(), out var card)) card.Update(c);
        }
        catch (EngineException) { }
    }

    public override void OnEvent(string ev) { if (ev == "alerts") _ = Load(); }
}
