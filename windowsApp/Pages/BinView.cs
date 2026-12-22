using System.Text.Json.Nodes;
using Akashic.Engine;
using Akashic.Ui;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;

namespace Akashic.Pages;

/// <summary>What was deleted, newest first: each can come back, or go for good.</summary>
public sealed class BinView : View
{
    private readonly Grid _host = new();
    private readonly TextBlock _count;
    private readonly Button _empty;
    private List<JsonObject> _rows = [];

    public BinView(MainWindow w) : base(w)
    {
        _empty = Sheets.Danger("Empty bin", () => Sheets.Confirm(W, "Empty the bin?",
            _rows.Count == 1 ? "1 item goes for good. It can't be brought back." : $"{_rows.Count} items go for good. They can't be brought back.", "Empty", async () =>
            {
                await Ask("binEmpty");
                await Load();
                _ = W.Recount();
            }));
        var (pane, inside, count) = Pane("Bin", "", false, _empty);
        _count = count;
        SetRow(_host, 1);
        inside.Children.Add(_host);
        Children.Add(pane);
    }

    public override async Task Load()
    {
        try { _rows = (await Ask("bin") as JsonArray)?.OfType<JsonObject>().ToList() ?? []; }
        catch (EngineException e) { _host.Children.Clear(); _host.Children.Add(Note(e.Message)); return; }
        Draw();
    }

    public override void OnEvent(string ev) { if (ev == "vault") _ = Load(); }

    /// <summary>The vault's own name for a kind of item, as the sidebar's.</summary>
    private static string Kind(string type) => type switch
    {
        "otp" => "codes", "login" => "logins", "env" => "sets", "keystore" => "keystores", "project" => "projects", "apikey" => "keys", "card" => "cards",
        "bank" => "banks", "upi" => "upi", "passcode" => "passcodes", "iddoc" => "ids", "vehicle" => "vehicles", "contact" => "contacts", "family" => "family",
        _ => "",
    };

    private void Draw()
    {
        _host.Children.Clear();
        _count.Text = $"{_rows.Count}";
        _empty.Visibility = _rows.Count > 0 ? Visibility.Visible : Visibility.Collapsed;
        if (_rows.Count == 0) { _host.Children.Add(Empty(Kit.G.Bin, "neutral", "The bin is empty")); return; }
        var list = new StackPanel { Spacing = 6, Padding = new Thickness(8, 0, 8, 14) };
        foreach (var r in _rows)
        {
            var id = r["id"]!.GetValue<string>();
            var title = r["title"]?.GetValue<string>() is { Length: > 0 } t ? t : "No name";
            var kind = Kind(r["type"]?.GetValue<string>() ?? "");
            var g = new Grid { ColumnSpacing = 12 };
            g.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
            g.ColumnDefinitions.Add(new ColumnDefinition());
            g.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
            g.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
            g.Children.Add(Kit.Tile(kind.Length > 0 ? Kit.Glyph(kind) : Kit.G.Bin, Kit.Solid(kind.Length > 0 ? kind : "neutral"), 36));
            var words = new StackPanel { VerticalAlignment = VerticalAlignment.Center, Spacing = 1 };
            words.Children.Add(Kit.T(title, 14, Kit.Bold));
            var what = MainWindow.Sections.FirstOrDefault(s => s.Key == kind).Label ?? "";
            var detail = string.Join(" · ", new[] { what, r["detail"]?.GetValue<string>() ?? "" }.Where(x => x.Length > 0));
            if (detail.Length > 0) words.Children.Add(Kit.T(detail, 12, null, Kit.Muted));
            SetColumn(words, 1);
            g.Children.Add(words);
            var when = Kit.T(Kit.Ago(r["at"]?.GetValue<long>() ?? 0), 11.5, null, Kit.Faint);
            SetColumn(when, 2);
            g.Children.Add(when);
            var acts = new StackPanel { Orientation = Orientation.Horizontal, VerticalAlignment = VerticalAlignment.Center };
            acts.Children.Add(Kit.IconBtn(Kit.G.Undo, "Put back", async () =>
            {
                try { await Ask("restore", new { ids = new[] { id } }); W.Say($"{title} is back"); await Load(); _ = W.Recount(); }
                catch (EngineException e) { W.Say(e.Message); }
            }));
            acts.Children.Add(Kit.IconBtn(Kit.G.Bin, "Delete for good", () => Sheets.Confirm(W, $"Delete {title} for good?", "It can't be brought back.", "Delete", async () =>
            {
                await Ask("binDelete", new { ids = new[] { id } });
                await Load();
                _ = W.Recount();
            }), 32, new SolidColorBrush(Kit.Tint("danger"))));
            SetColumn(acts, 3);
            g.Children.Add(acts);
            list.Children.Add(Kit.Row(g));
        }
        _host.Children.Add(new ScrollViewer { Content = list, VerticalScrollBarVisibility = ScrollBarVisibility.Auto });
    }
}
