using System.Text.Json.Nodes;
using Akashic.Engine;
using Akashic.Ui;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;

namespace Akashic.Pages;

/// <summary>
/// A kind of item as a table, with the chosen row's details beside it. Also the results of a
/// search over every kind.
/// </summary>
public sealed class ItemsView : View
{
    private readonly string _kind;
    private readonly string _label;
    private readonly string? _query;
    private string? _select;
    private readonly ListView _list = new() { SelectionMode = ListViewSelectionMode.Single, Padding = new Thickness(0, 0, 0, 12) };
    private readonly Grid _detail = new();
    private readonly Grid _listHost = new();
    private readonly TextBlock _count;
    private List<JsonObject> _rows = [];
    /// <summary>The form is open beside the list: what the vault says meanwhile leaves it alone.</summary>
    private bool _editing;
    private bool _filling;

    /// <summary>The kinds this page can add to: every one but the results of a search, and recovery codes (they belong to a 2FA code).</summary>
    private bool CanAdd => _kind is not ("search" or "recovery");

    public ItemsView(MainWindow w, string kind, string label, string? select, string? query = null) : base(w)
    {
        _kind = kind; _label = label; _select = select; _query = query;
        ColumnDefinitions.Add(new ColumnDefinition());
        ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(380) });
        ColumnSpacing = 12;

        var (pane, inside, count) = CanAdd ? Pane(label, "", false, Kit.Btn("New", Kit.G.Add, true, () => Edit(_kind, ""))) : Pane(label, "", false);
        _count = count;
        var body = new Grid();
        body.RowDefinitions.Add(new RowDefinition { Height = GridLength.Auto });
        body.RowDefinitions.Add(new RowDefinition { Height = new GridLength(1, GridUnitType.Star) });
        SetRow(_listHost, 1);
        _listHost.Children.Add(_list);
        body.Children.Add(_listHost);
        SetRow(body, 1);
        inside.Children.Add(body);
        Children.Add(pane);

        var dpane = Kit.Card(_detail, 0);
        SetColumn(dpane, 1);
        Children.Add(dpane);

        _list.SelectionChanged += (_, _) =>
        {
            if (_list.SelectedIndex < 0 || _list.SelectedIndex >= _rows.Count) return;
            // A list redrawn under an open form keeps the form; a row the user picks leaves it.
            if (_editing && _filling) return;
            _editing = false;
            var r = _rows[_list.SelectedIndex];
            _select = r["id"]!.GetValue<string>();
            _ = ShowDetail(r["kind"]!.GetValue<string>(), _select);
        };
    }

    private bool Logins => _kind == "logins";

    public override async Task Load()
    {
        try
        {
            var r = _kind == "search" ? await Ask("search", new { q = _query }) : await Ask("list", new { kind = _kind });
            _rows = (r as JsonArray)?.OfType<JsonObject>().ToList() ?? [];
        }
        catch (EngineException e) { _listHost.Children.Clear(); _listHost.Children.Add(Note(e.Message)); return; }
        Fill();
    }

    public override void OnEvent(string ev) { if (ev == "vault") _ = Load(); }

    private void Fill()
    {
        _count.Text = _rows.Count == 1 ? "1" : $"{_rows.Count}";
        _list.Items.Clear();
        if (_rows.Count == 0)
        {
            _listHost.Children.Clear();
            _listHost.Children.Add(Empty(Kit.Glyph(_kind == "search" ? "logins" : _kind), _kind == "search" ? "neutral" : _kind, _kind == "search" ? $"Nothing matches \"{_query}\"" : "Nothing here yet"));
            if (!_editing) _detail.Children.Clear();
            return;
        }
        if (!_listHost.Children.Contains(_list)) { _listHost.Children.Clear(); _listHost.Children.Add(_list); }
        foreach (var r in _rows) _list.Items.Add(RowView(r));
        var at = _select == null ? 0 : Math.Max(0, _rows.FindIndex(r => r["id"]?.GetValue<string>() == _select));
        _filling = true;
        try { _list.SelectedIndex = at; } finally { _filling = false; }
    }

    /// <summary>One item as a floating glass row: its tile, its name and one quiet line, and at the right what matters most.</summary>
    private UIElement RowView(JsonObject r)
    {
        var kind = r["kind"]!.GetValue<string>();
        var g = new Grid { ColumnSpacing = 12 };
        g.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        g.ColumnDefinitions.Add(new ColumnDefinition());
        g.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        var tile = Kit.NameTile(kind, r["title"]!.GetValue<string>(), r["color"]?.GetValue<string>() ?? "", 36, r["logo"]?.GetValue<string>());
        _brands[r["id"]!.GetValue<string>()] = (r["color"]?.GetValue<string>() ?? "", r["logo"]?.GetValue<string>());
        tile.VerticalAlignment = VerticalAlignment.Center;
        g.Children.Add(tile);
        var words = new StackPanel { VerticalAlignment = VerticalAlignment.Center, Spacing = 1 };
        words.Children.Add(Kit.T(r["title"]!.GetValue<string>(), 14, Kit.Bold));
        var sub = _kind == "search" ? MainWindow.Sections.FirstOrDefault(s => s.Key == kind).Label ?? kind
            : Logins ? string.Join(" · ", new[] { r["username"]?.GetValue<string>() ?? "", r["host"]?.GetValue<string>() ?? "" }.Where(x => x.Length > 0))
            : r["sub"]?.GetValue<string>() ?? "";
        if (sub.Length > 0) words.Children.Add(Kit.T(sub, 12, null, Kit.Muted));
        Put(g, 1, words);
        var right = new StackPanel { VerticalAlignment = VerticalAlignment.Center, HorizontalAlignment = HorizontalAlignment.Right, Spacing = 4 };
        if (Logins && r["hasPassword"]?.GetValue<bool>() == true)
        {
            var level = r["strength"]?.GetValue<int>() ?? 0;
            var color = level >= 3 ? Kit.Tint("good") : level == 2 ? Kit.Tint("keys") : Kit.Tint("danger");
            var meter = Kit.Meter(level / 4.0, color, 64);
            meter.HorizontalAlignment = HorizontalAlignment.Right;
            right.Children.Add(meter);
        }
        var when = Kit.T(Kit.Ago(r["updated"]?.GetValue<long>() ?? 0), 11.5, null, Kit.Faint);
        when.HorizontalAlignment = HorizontalAlignment.Right;
        right.Children.Add(when);
        Put(g, 2, right);
        var card = Kit.Row(g);
        card.Margin = new Thickness(0, 3, 0, 3);
        return card;
    }

    private static void Put(Grid g, int col, FrameworkElement e) { SetColumn(e, col); g.Children.Add(e); }

    // ---- the detail ----

    private readonly Dictionary<string, string> _shown = [];
    /// <summary>Each row's brand colour and logo, so its page shows the same tile.</summary>
    private readonly Dictionary<string, (string Color, string? Logo)> _brands = [];

    private async Task ShowDetail(string kind, string id)
    {
        _shown.Clear();
        JsonObject? d;
        try { d = await Ask("detail", new { kind, id }) as JsonObject; }
        catch (EngineException e) { _detail.Children.Clear(); _detail.Children.Add(Note(e.Message)); return; }
        if (d == null || _select != id) return;
        DrawDetail(kind, id, d);
    }

    private void DrawDetail(string kind, string id, JsonObject d)
    {
        _detail.Children.Clear();
        var s = new StackPanel();
        var head = new Grid { Padding = new Thickness(18, 18, 10, 18), ColumnSpacing = 12 };
        head.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        head.ColumnDefinitions.Add(new ColumnDefinition());
        head.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        var title = d["title"]!.GetValue<string>();
        var brand = _brands.GetValueOrDefault(id);
        head.Children.Add(Kit.NameTile(kind, title, d["color"]?.GetValue<string>() is { Length: > 0 } c ? c : brand.Color ?? "", 44, brand.Logo));
        var names = new StackPanel { VerticalAlignment = VerticalAlignment.Center };
        names.Children.Add(Kit.T(title, 16, Kit.Heavy));
        var sub = d["sub"]?.GetValue<string>() ?? "";
        var when = Kit.Date(d["updated"]?.GetValue<long>() ?? 0);
        names.Children.Add(Kit.T(string.Join(" · ", new[] { sub, when.Length > 0 ? "Changed " + when : "" }.Where(x => x.Length > 0)), 12, null, Kit.Muted));
        SetColumn(names, 1);
        head.Children.Add(names);
        var acts = new StackPanel { Orientation = Orientation.Horizontal, VerticalAlignment = VerticalAlignment.Center };
        acts.Children.Add(Kit.IconBtn(Kit.G.Edit, "Edit", () => Edit(kind, id)));
        // A project goes from its own page, where what it leaves behind is said.
        if (kind != "projects") acts.Children.Add(Kit.IconBtn(Kit.G.Bin, "Delete", () => _ = Delete(kind, id, title), 32, new SolidColorBrush(Kit.Tint("danger"))));
        SetColumn(acts, 2);
        head.Children.Add(acts);
        s.Children.Add(head);
        foreach (var f in (d["fields"] as JsonArray)?.OfType<JsonObject>() ?? []) s.Children.Add(FieldRow(kind, id, f));
        _detail.Children.Add(new ScrollViewer { Content = s, VerticalScrollBarVisibility = ScrollBarVisibility.Auto });
    }

    // ---- adding, changing, deleting ----

    /// <summary>The form in place of the details: an empty one for a new item, a filled one to change it.</summary>
    private void Edit(string kind, string id)
    {
        _editing = true;
        _shown.Clear();
        _detail.Children.Clear();
        _detail.Children.Add(new FormPane(W, kind, id, saved =>
        {
            _editing = false;
            if (saved != null) { _select = saved; _ = Load(); _ = W.Recount(); return; }
            _detail.Children.Clear();
            if (_select != null && _rows.FirstOrDefault(r => r["id"]?.GetValue<string>() == _select) is { } row) _ = ShowDetail(row["kind"]!.GetValue<string>(), _select);
        }));
    }

    /// <summary>To the bin, with a moment to take it back.</summary>
    private async Task Delete(string kind, string id, string title)
    {
        try { await Ask("delete", new { kind, ids = new[] { id } }); }
        catch (EngineException e) { W.Say(e.Message); return; }
        _select = null;
        _detail.Children.Clear();
        W.Say($"{title} moved to the bin", "Undo", async () =>
        {
            try { await Ask("restore", new { ids = new[] { id } }); _select = id; }
            catch (EngineException e) { W.Say(e.Message); }
        });
    }

    private UIElement FieldRow(string kind, string id, JsonObject f)
    {
        var k = f["k"]!.GetValue<string>();
        var label = f["label"]!.GetValue<string>();
        var secret = f["secret"]?.GetValue<bool>() == true;
        var mono = f["mono"]?.GetValue<bool>() == true;
        var link = f["link"]?.GetValue<bool>() == true;
        var plain = f["value"]?.GetValue<string>() ?? "";
        var g = new Grid { Padding = new Thickness(14, 9, 8, 9), Margin = new Thickness(12, 3, 12, 3), CornerRadius = new CornerRadius(14), Background = Kit.Glass2 };
        g.ColumnDefinitions.Add(new ColumnDefinition());
        g.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        var left = new StackPanel { Spacing = 2 };
        left.Children.Add(Kit.T(label, 11.5, Kit.Semi, Kit.Muted));
        var value = Kit.T(secret ? new string('•', Math.Clamp(f["length"]?.GetValue<int>() ?? 10, 6, 16)) : plain, 13.5, Kit.Semi, secret ? Kit.Muted : Kit.Ink, mono && !secret, wrap: !secret && !mono);
        value.IsTextSelectionEnabled = !secret;
        left.Children.Add(value);
        g.Children.Add(left);
        var acts = new StackPanel { Orientation = Orientation.Horizontal, VerticalAlignment = VerticalAlignment.Center };
        if (secret)
        {
            DispatcherTimer? hide = null;
            acts.Children.Add(Kit.IconBtn(Kit.G.Eye, "Show", async () =>
            {
                if (_shown.ContainsKey(k)) { _shown.Remove(k); value.Text = new string('•', 10); value.FontFamily = Kit.Font; value.Foreground = Kit.Muted; value.IsTextSelectionEnabled = false; return; }
                try
                {
                    var v = (await Ask("reveal", new { kind, id, k }))?.GetValue<string>() ?? "";
                    _shown[k] = v;
                    value.Text = v; value.FontFamily = mono ? Kit.Mono : Kit.Font; value.Foreground = Kit.Ink; value.IsTextSelectionEnabled = true;
                    value.TextWrapping = TextWrapping.Wrap;
                    // A value shown hides again on its own.
                    hide?.Stop();
                    hide = new DispatcherTimer { Interval = TimeSpan.FromSeconds(30) };
                    hide.Tick += (_, _) => { hide.Stop(); _shown.Remove(k); value.Text = new string('•', 10); value.FontFamily = Kit.Font; value.Foreground = Kit.Muted; value.IsTextSelectionEnabled = false; };
                    hide.Start();
                }
                catch (EngineException e) { W.Say(e.Message); }
            }, 30));
            acts.Children.Add(Kit.IconBtn(Kit.G.Copy, "Copy", () => _ = W.Copy(kind, id, k, label), 30));
        }
        else
        {
            if (link && Uri.TryCreate(plain.Contains("://") ? plain : "https://" + plain, UriKind.Absolute, out var uri))
                acts.Children.Add(Kit.IconBtn(Kit.G.Open, "Open", () => _ = Windows.System.Launcher.LaunchUriAsync(uri), 30));
            // A fact the app works out (how strong a password is) has nothing worth copying.
            if (label != "Strength") acts.Children.Add(Kit.IconBtn(Kit.G.Copy, "Copy", () => W.CopyPlain(plain, label), 30));
        }
        SetColumn(acts, 1);
        g.Children.Add(acts);
        return g;
    }
}
