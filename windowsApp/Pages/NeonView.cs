using System.Text.Json.Nodes;
using Akashic.Engine;
using Akashic.Ui;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;

namespace Akashic.Pages;

/// <summary>Neon: storage of all projects over time, this month's compute, and every project with its use against the free plan.</summary>
public sealed class NeonView : View
{
    private readonly Grid _host = new();
    private readonly TextBlock _sub;

    public NeonView(MainWindow w) : base(w)
    {
        var (pane, inside, sub) = Pane("Neon", "", Kit.Btn("Reload", Kit.G.Refresh, false, () => _ = Load()));
        _sub = sub;
        SetRow(_host, 1);
        inside.Children.Add(_host);
        Children.Add(pane);
    }

    /// <summary>All projects' storage a day: only days with a figure for every project, so a gap never reads low.</summary>
    public static List<(long, double)> Total(JsonObject n)
    {
        var each = (n["projects"] as JsonArray)?.OfType<JsonObject>().Select(p =>
            (p["storageDays"] as JsonArray)?.OfType<JsonArray>().ToDictionary(d => d[0]!.GetValue<long>(), d => d[1]!.GetValue<double>()) ?? []).ToList() ?? [];
        if (each.Count == 0) return [];
        return each.SelectMany(d => d.Keys).Distinct().Order().Where(day => each.All(d => d.ContainsKey(day))).Select(day => (day, each.Sum(d => d[day]))).ToList();
    }

    public override async Task Load()
    {
        _host.Children.Clear();
        _host.Children.Add(Busy());
        JsonObject? n;
        try { n = await Ask("neon", timeout: TimeSpan.FromSeconds(60)) as JsonObject; }
        catch (EngineException e) { _host.Children.Clear(); _host.Children.Add(Note(e.Message)); return; }
        _host.Children.Clear();
        if (n?["signedIn"]?.GetValue<bool>() != true)
        {
            _host.Children.Add(Empty(Kit.G.Db, "neon", "Neon isn't connected."));
            return;
        }
        var free = n["free"]?.GetValue<bool>() == true;
        _sub.Text = (n["org"]?.GetValue<string>() ?? "") + (free ? " · Free plan" : "");
        var projects = (n["projects"] as JsonArray)?.OfType<JsonObject>().ToList() ?? [];
        var s = new StackPanel { Spacing = 12, Margin = new Thickness(18, 0, 18, 18) };

        var charts = new Grid { ColumnSpacing = 12 };
        charts.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1.4, GridUnitType.Star) });
        charts.ColumnDefinitions.Add(new ColumnDefinition());
        var total = Total(n);
        UIElement storage = total.Count > 1
            ? new LineChart("Storage, all projects", Kit.Tint("neon"), total, Kit.Bytes)
            : new BarList("Storage" + (free ? " of 1 GB each" : ""), Kit.Tint("neon"), projects.OrderByDescending(p => p["storage"]!.GetValue<double>())
                .Select(p => (p["name"]!.GetValue<string>(), p["storage"]!.GetValue<double>(), Kit.Bytes(p["storage"]!.GetValue<double>()), free ? (double?)1e9 : null)));
        charts.Children.Add(Inner(storage));
        var compute = new BarList("Compute this month" + (free ? " of 100 h each" : ""), Kit.Tint("neon"), projects.OrderByDescending(p => p["compute"]!.GetValue<double>())
            .Select(p => (p["name"]!.GetValue<string>(), p["compute"]!.GetValue<double>(), Kit.Hours(p["compute"]!.GetValue<double>()), free ? (double?)360000 : null)));
        var c2 = Inner(compute);
        SetColumn(c2, 1);
        charts.Children.Add(c2);
        s.Children.Add(charts);

        // The projects as a table: storage and compute as bars against the free limits.
        var table = new StackPanel();
        table.Children.Add(Columns(Kit.Caps("Project"), Kit.Caps("Region"), Kit.Caps("Postgres"), Kit.Caps(free ? "Storage of 1 GB" : "Storage"), Kit.Caps(free ? "Compute of 100 h" : "Compute"), Kit.Caps("In Akashic")));
        foreach (var p in projects)
        {
            var name = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 10 };
            name.Children.Add(Kit.Tile(Kit.G.Db, Kit.C("#00A37E"), 26));
            name.Children.Add(Kit.T(p["name"]!.GetValue<string>(), 13, Kit.Bold));
            var st = p["storage"]!.GetValue<double>(); var cp = p["compute"]!.GetValue<double>();
            var stCell = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8 };
            stCell.Children.Add(Kit.Meter(free ? st / 1e9 : 0, Kit.Tint("neon")));
            stCell.Children.Add(Kit.T(Kit.Bytes(st), 12, null, Kit.Muted));
            var cpCell = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8 };
            cpCell.Children.Add(Kit.Meter(free ? cp / 360000 : 0, Kit.Tint("neon")));
            cpCell.Children.Add(Kit.T(Kit.Hours(cp), 12, null, Kit.Muted));
            var inVault = p["inVault"]?.GetValue<bool>() == true;
            var row = Columns(name, Kit.T(p["region"]?.GetValue<string>() ?? "", 12.5, null, Kit.Muted), Kit.T($"{p["pg"]}", 12.5, null, Kit.Muted), stCell, cpCell,
                Kit.T(inVault ? "Saved" : "—", 12.5, inVault ? Kit.Semi : null, inVault ? new SolidColorBrush(Kit.Tint("good")) : Kit.Faint));
            row.Background = Kit.Glass2; row.CornerRadius = new CornerRadius(14); row.Padding = new Thickness(12, 8, 12, 8); row.Margin = new Thickness(0, 3, 0, 3);
            table.Children.Add(row);
        }
        s.Children.Add(table);
        _host.Children.Add(new ScrollViewer { Content = s, VerticalScrollBarVisibility = ScrollBarVisibility.Auto });
    }

    private static Border Inner(UIElement e) => new() { Child = e, Padding = new Thickness(16, 14, 16, 14), CornerRadius = new CornerRadius(16), Background = Kit.Glass2 };

    private static Grid Columns(params FrameworkElement[] cells)
    {
        var g = new Grid { ColumnSpacing = 12, MinHeight = 42, Padding = new Thickness(8, 0, 8, 0) };
        double[] w = [2.2, 1.6, 0.8, 1.8, 1.8, 1.0];
        foreach (var x in w) g.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(x, GridUnitType.Star) });
        for (var i = 0; i < cells.Length; i++) { cells[i].VerticalAlignment = VerticalAlignment.Center; SetColumn(cells[i], i); g.Children.Add(cells[i]); }
        return g;
    }
}

/// <summary>What Akashic said since the vault opened, newest first.</summary>
public sealed class AlertsView : View
{
    private readonly Grid _host = new();

    public AlertsView(MainWindow w) : base(w)
    {
        var (pane, inside, _) = Pane("Alerts", "", false);
        SetRow(_host, 1);
        inside.Children.Add(_host);
        Children.Add(pane);
    }

    public static UIElement Row(JsonObject a)
    {
        var kind = a["kind"]?.GetValue<string>() ?? "";
        var (glyph, tint) = kind switch
        {
            "FREE_LIMIT" => (Kit.G.Chart, "danger"),
            "TOKEN_NEW" => (Kit.G.Key, "cloud"),
            "SYNC_FAILED" or "PROJECT_GONE" => (Kit.G.Warning, "danger"),
            "SERVICE_CHANGED" => (Kit.G.Sync, "keys"),
            "BIRTHDAY" => (Kit.G.Contact, "contacts"),
            _ => (Kit.G.Bell, "neutral"),
        };
        var g = new Grid { ColumnSpacing = 12, Padding = new Thickness(0, 6, 0, 6) };
        g.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        g.ColumnDefinitions.Add(new ColumnDefinition());
        g.Children.Add(Kit.Tile(glyph, Kit.Solid(tint), 28));
        var t = new StackPanel();
        t.Children.Add(Kit.T(a["title"]?.GetValue<string>() ?? "", 13, Kit.Bold));
        t.Children.Add(Kit.T(a["text"]?.GetValue<string>() ?? "", 12, null, Kit.Muted, wrap: true));
        SetColumn(t, 1);
        g.Children.Add(t);
        return g;
    }

    public override async Task Load()
    {
        _host.Children.Clear();
        try
        {
            var a = await Ask("alerts") as JsonObject;
            await Ask("seen");
            var list = (a?["list"] as JsonArray)?.OfType<JsonObject>().ToList() ?? [];
            if (list.Count == 0) { _host.Children.Add(Empty(Kit.G.Bell, "neutral", "Nothing to tell since the vault opened")); return; }
            var s = new StackPanel { Margin = new Thickness(18, 0, 18, 18) };
            foreach (var x in list) s.Children.Add(Row(x));
            _host.Children.Add(new ScrollViewer { Content = s });
        }
        catch (EngineException e) { _host.Children.Add(Note(e.Message)); }
    }

    public override void OnEvent(string ev) { if (ev == "alerts") _ = Load(); }
}
