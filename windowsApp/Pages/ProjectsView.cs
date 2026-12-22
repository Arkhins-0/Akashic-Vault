using System.Text.Json.Nodes;
using Akashic.Engine;
using Akashic.Ui;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;

namespace Akashic.Pages;

/// <summary>
/// Projects: the list on the left, and the chosen project as one grid of its values a tab per app,
/// names down and places across, with its services and source zips beside it.
/// </summary>
public sealed class ProjectsView : View
{
    private readonly ListView _list = new() { SelectionMode = ListViewSelectionMode.Single, Padding = new Thickness(6, 0, 6, 8) };
    private readonly Grid _project = new();
    private readonly Grid _side = new();
    private List<JsonObject> _rows = [];
    private string? _select;
    private int _app;

    public ProjectsView(MainWindow w, string? select) : base(w)
    {
        _select = select;
        ColumnSpacing = 12;
        ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(240) });
        ColumnDefinitions.Add(new ColumnDefinition());
        ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(250) });

        var (pane, inside, _) = Pane("Projects", "", Kit.IconBtn(Kit.G.Add, "New project", () => Edit(""), 32, new SolidColorBrush(Kit.Accent)));
        SetRow(_list, 1);
        inside.Children.Add(_list);
        Children.Add(pane);
        var mid = Kit.Card(_project, 0);
        SetColumn(mid, 1);
        Children.Add(mid);
        var side = Kit.Card(_side, 0);
        SetColumn(side, 2);
        Children.Add(side);

        _list.SelectionChanged += (_, _) =>
        {
            if (_list.SelectedIndex < 0 || _list.SelectedIndex >= _rows.Count) return;
            var id = _rows[_list.SelectedIndex]["id"]!.GetValue<string>();
            if (id != _select) _app = 0;
            _select = id;
            _ = Show(id);
        };
    }

    public override async Task Load()
    {
        try { _rows = (await Ask("list", new { kind = "projects" }) as JsonArray)?.OfType<JsonObject>().ToList() ?? []; }
        catch (EngineException e) { _project.Children.Clear(); _project.Children.Add(Note(e.Message)); return; }
        _list.Items.Clear();
        if (_rows.Count == 0) { _project.Children.Clear(); _side.Children.Clear(); _project.Children.Add(Empty(Kit.G.Folder, "projects", "No projects yet")); return; }
        foreach (var r in _rows)
        {
            var row = new Grid { ColumnSpacing = 10, Height = 46 };
            row.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
            row.ColumnDefinitions.Add(new ColumnDefinition());
            row.Children.Add(Kit.Tile(Kit.G.Folder, Kit.Solid("projects"), 28));
            var t = new StackPanel { VerticalAlignment = VerticalAlignment.Center };
            t.Children.Add(Kit.T(r["title"]!.GetValue<string>(), 13, Kit.Bold));
            t.Children.Add(Kit.T(r["sub"]?.GetValue<string>() ?? "", 11.5, null, Kit.Muted));
            SetColumn(t, 1);
            row.Children.Add(t);
            _list.Items.Add(row);
        }
        _list.SelectedIndex = _select == null ? 0 : Math.Max(0, _rows.FindIndex(r => r["id"]?.GetValue<string>() == _select));
    }

    public override void OnEvent(string ev) { if (ev == "vault") _ = Load(); }

    private void Edit(string id) => W.Sheet(close => new FormPane(W, "projects", id, saved =>
    {
        close();
        if (saved != null) { _select = saved; _ = Load(); _ = W.Recount(); }
    }), 500);

    private async Task Show(string id)
    {
        JsonObject? p;
        try { p = await Ask("project", new { id }) as JsonObject; }
        catch (EngineException e) { _project.Children.Clear(); _project.Children.Add(Note(e.Message)); return; }
        if (p == null || id != _select) return;
        DrawProject(p);
        DrawSide(p);
    }

    private void DrawProject(JsonObject p)
    {
        _project.Children.Clear();
        _project.RowDefinitions.Clear();
        _project.RowDefinitions.Add(new RowDefinition { Height = GridLength.Auto });
        _project.RowDefinitions.Add(new RowDefinition { Height = GridLength.Auto });
        _project.RowDefinitions.Add(new RowDefinition());
        var head = new Grid { Padding = new Thickness(18, 16, 10, 10), ColumnSpacing = 12 };
        head.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        head.ColumnDefinitions.Add(new ColumnDefinition());
        head.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        head.Children.Add(Kit.Tile(Kit.G.Folder, Kit.Solid("projects"), 40));
        var open = _select ?? "";
        var called = p["name"]!.GetValue<string>();
        var acts = new StackPanel { Orientation = Orientation.Horizontal, VerticalAlignment = VerticalAlignment.Center };
        acts.Children.Add(Kit.IconBtn(Kit.G.Edit, "Edit", () => Edit(open)));
        acts.Children.Add(Kit.IconBtn(Kit.G.Bin, "Delete", () => Sheets.Confirm(W, $"Delete {called}?", "Its env sets, keys and keystores stay in the vault, without a project.", "Delete", async () =>
        {
            await Ask("delete", new { kind = "projects", ids = new[] { open } });
            _select = null;
            _ = W.Recount();
        }), 32, new SolidColorBrush(Kit.Tint("danger"))));
        SetColumn(acts, 2);
        head.Children.Add(acts);
        var names = new StackPanel { VerticalAlignment = VerticalAlignment.Center };
        names.Children.Add(Kit.T(p["name"]!.GetValue<string>(), 20, Kit.Heavy));
        var apps = (p["apps"] as JsonArray)?.OfType<JsonObject>().ToList() ?? [];
        var repo = p["repo"]?.GetValue<string>() ?? "";
        names.Children.Add(Kit.T(string.Join(" · ", new[] { repo, apps.Count == 1 ? "1 app" : $"{apps.Count} apps" }.Where(x => x.Length > 0)), 12.5, null, Kit.Muted));
        SetColumn(names, 1);
        head.Children.Add(names);
        _project.Children.Add(head);
        if (apps.Count == 0) { var e = Empty(Kit.G.Doc, "sets", "No values in this project yet"); SetRow((FrameworkElement)e, 2); _project.Children.Add(e); return; }
        _app = Math.Clamp(_app, 0, apps.Count - 1);

        // A tab per app.
        var tabs = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 4, Padding = new Thickness(14, 0, 14, 0), BorderBrush = Kit.Line, BorderThickness = new Thickness(0, 0, 0, 1) };
        for (var i = 0; i < apps.Count; i++)
        {
            var on = i == _app;
            var label = Kit.T(apps[i]["name"]!.GetValue<string>(), 13, on ? Kit.Bold : Kit.Semi, on ? Kit.Ink : Kit.Muted);
            var tab = new Button
            {
                Content = label, Background = new SolidColorBrush(Microsoft.UI.Colors.Transparent), CornerRadius = new CornerRadius(0), Padding = new Thickness(12, 8, 12, 8),
                BorderBrush = on ? new SolidColorBrush(Kit.Tint("projects")) : new SolidColorBrush(Microsoft.UI.Colors.Transparent), BorderThickness = new Thickness(0, 0, 0, 2),
            };
            var at = i;
            tab.Click += (_, _) => { _app = at; DrawProject(p); };
            tabs.Children.Add(tab);
        }
        SetRow(tabs, 1);
        _project.Children.Add(tabs);

        var app = apps[_app];
        var places = (app["places"] as JsonArray)?.Select(x => x!.GetValue<string>()).ToList() ?? [];
        var rows = (app["rows"] as JsonArray)?.OfType<JsonObject>().ToList() ?? [];
        var grid = new Grid { Padding = new Thickness(18, 8, 18, 18), ColumnSpacing = 14 };
        grid.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto, MinWidth = 150 });
        // Places share the width; past four they keep a minimum and the grid scrolls sideways.
        var wide = places.Count > 4;
        foreach (var _ in places) grid.ColumnDefinitions.Add(new ColumnDefinition { Width = wide ? GridLength.Auto : new GridLength(1, GridUnitType.Star), MinWidth = 100 });
        grid.RowDefinitions.Add(new RowDefinition { Height = GridLength.Auto });
        var nameHead = Kit.Caps("Variable");
        nameHead.Margin = new Thickness(0, 0, 0, 8);
        grid.Children.Add(nameHead);
        for (var c = 0; c < places.Count; c++)
        {
            var h = Kit.Caps(places[c]);
            h.Margin = new Thickness(0, 0, 0, 8);
            h.MaxWidth = 180;
            h.TextTrimming = TextTrimming.CharacterEllipsis;
            ToolTipService.SetToolTip(h, places[c]);
            SetColumn(h, c + 1);
            grid.Children.Add(h);
        }
        for (var r = 0; r < rows.Count; r++)
        {
            grid.RowDefinitions.Add(new RowDefinition { Height = new GridLength(44) });
            // Each variable is its own soft strip, a few pixels from the next: no lines between rows.
            var line = new Border { Background = Kit.Glass2, CornerRadius = new CornerRadius(12), Margin = new Thickness(-10, 2, -10, 2) };
            SetRow(line, r + 1); SetColumnSpan(line, places.Count + 1);
            grid.Children.Add(line);
            var key = Kit.T(rows[r]["key"]!.GetValue<string>(), 12, Kit.Bold, mono: true);
            SetRow(key, r + 1);
            grid.Children.Add(key);
            var cells = (rows[r]["cells"] as JsonArray)?.Select(x => x!.GetValue<string>()).ToList() ?? [];
            for (var c = 0; c < cells.Count; c++)
            {
                var cell = Cell(cells[c]);
                SetRow(cell, r + 1); SetColumn(cell, c + 1);
                grid.Children.Add(cell);
            }
        }
        var scroll = new ScrollViewer { Content = grid, HorizontalScrollBarVisibility = wide ? ScrollBarVisibility.Auto : ScrollBarVisibility.Disabled, VerticalScrollBarVisibility = ScrollBarVisibility.Auto, HorizontalScrollMode = wide ? ScrollMode.Auto : ScrollMode.Disabled };
        SetRow(scroll, 2);
        _project.Children.Add(scroll);
    }

    /// <summary>A grid cell: the same as the other places in green, different in amber, alone, empty or missing.</summary>
    private static FrameworkElement Cell(string state)
    {
        if (state == "none") return Kit.T("—", 13, null, Kit.Faint);
        var (glyph, text, kind) = state switch
        {
            "same" => (Kit.G.Check, "same", "good"),
            "differs" => (Kit.G.Warning, "differs", "keys"),
            "empty" => (Kit.G.Warning, "empty", "danger"),
            _ => (Kit.G.Check, "set", "neutral"),
        };
        var row = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 5 };
        row.Children.Add(Kit.Icon(glyph, 11, new SolidColorBrush(Kit.Tint(kind))));
        row.Children.Add(Kit.T(text, 11.5, Kit.Semi, mono: true));
        return new Border { Child = row, Padding = new Thickness(8, 3, 8, 3), CornerRadius = new CornerRadius(6), Background = Kit.B(Kit.Tint(kind), 0.18), HorizontalAlignment = HorizontalAlignment.Left, VerticalAlignment = VerticalAlignment.Center };
    }

    private void DrawSide(JsonObject p)
    {
        _side.Children.Clear();
        var s = new StackPanel { Padding = new Thickness(18), Spacing = 8 };
        s.Children.Add(Kit.T("Services", 15, Kit.Heavy));
        var services = (p["services"] as JsonArray)?.Select(x => x!.GetValue<string>()).ToList() ?? [];
        if (services.Count == 0) s.Children.Add(Kit.T("None linked yet.", 12.5, null, Kit.Muted));
        foreach (var name in services) s.Children.Add(Line(ServiceTile(name), Pretty(name), null));
        var keys = p["keys"]?.GetValue<int>() ?? 0;
        var stores = p["keystores"]?.GetValue<int>() ?? 0;
        if (keys + stores > 0)
        {
            s.Children.Add(Gap());
            s.Children.Add(Kit.T("Also kept", 15, Kit.Heavy));
            if (keys > 0) s.Children.Add(Line(Kit.Tile(Kit.G.Key, Kit.Solid("keys"), 26), keys == 1 ? "1 API key" : $"{keys} API keys", null));
            if (stores > 0) s.Children.Add(Line(Kit.Tile(Kit.G.Keystore, Kit.Solid("keystores"), 26), stores == 1 ? "1 keystore" : $"{stores} keystores", null));
        }
        var zips = (p["zips"] as JsonArray)?.OfType<JsonObject>().ToList() ?? [];
        s.Children.Add(Gap());
        s.Children.Add(Kit.T("Source zips", 15, Kit.Heavy));
        if (zips.Count == 0) s.Children.Add(Kit.T("None uploaded.", 12.5, null, Kit.Muted));
        foreach (var z in zips.Take(8))
        {
            var store = z["store"]?.GetValue<string>() switch { "drive" => "Google Drive", "s3" => "Your bucket", _ => "Akashic cloud" };
            s.Children.Add(Line(Kit.Tile(Kit.G.Zip, Kit.Solid("neutral"), 26), z["name"]!.GetValue<string>(),
                $"{Kit.Date(z["at"]?.GetValue<long>() ?? 0)} · {Kit.Bytes(z["size"]?.GetValue<double>() ?? 0)} · {store}"));
        }
        _side.Children.Add(new ScrollViewer { Content = s });
    }

    private static string Pretty(string s) => s.Length == 0 ? s : s switch
    {
        "github" => "GitHub", "vercel" => "Vercel", "firebase" => "Firebase", "neon" => "Neon", "supabase" => "Supabase",
        "cloudflare" => "Cloudflare", "netlify" => "Netlify", "aws" => "AWS", "android" => "Android", "dotenv" or "env" => ".env files", "windows" => "Windows",
        _ => char.ToUpperInvariant(s[0]) + s[1..],
    };

    /// <summary>.env files in the env-set green with the file symbol; a service in the cloud violet with its first letter.</summary>
    private static Border ServiceTile(string name) => name is "env" or "dotenv"
        ? Kit.Tile(Kit.G.Doc, Kit.Solid("sets"), 26)
        : Kit.Tile(Kit.G.Cloud, Kit.Solid("cloud"), 26, Pretty(name)[..1]);

    private static UIElement Gap() => new Border { Height = 8 };

    private static UIElement Line(FrameworkElement tile, string title, string? sub)
    {
        var g = new Grid { ColumnSpacing = 10, Padding = new Thickness(0, 4, 0, 4) };
        g.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        g.ColumnDefinitions.Add(new ColumnDefinition());
        tile.VerticalAlignment = VerticalAlignment.Center;
        g.Children.Add(tile);
        var t = new StackPanel { VerticalAlignment = VerticalAlignment.Center };
        t.Children.Add(Kit.T(title, 13, Kit.Semi));
        if (sub != null) t.Children.Add(Kit.T(sub, 11.5, null, Kit.Muted));
        SetColumn(t, 1);
        g.Children.Add(t);
        return g;
    }
}
