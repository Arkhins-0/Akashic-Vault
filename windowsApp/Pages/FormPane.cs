using System.Text.Json.Nodes;
using Akashic.Engine;
using Akashic.Ui;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Input;
using Microsoft.UI.Xaml.Media;

namespace Akashic.Pages;

/// <summary>
/// The form to add an item or change one. The engine says what to ask for; this draws it, sends
/// back what was typed, and shows the engine's own reason when it can't be saved.
/// </summary>
public sealed class FormPane : Grid
{
    private readonly MainWindow _w;
    private readonly string _kind;
    private readonly string _id;
    private readonly Action<string?> _done;
    private readonly StackPanel _fields = new() { Padding = new Thickness(0, 0, 0, 16) };
    private readonly TextBlock _title = Kit.T("", 16, Kit.Heavy);
    private readonly TextBlock _error = Sheets.Error();
    private readonly Button _save;
    private readonly List<(string K, Func<JsonNode?> Read)> _reads = [];
    private readonly ScrollViewer _scroll;

    /// <param name="done">The id of what was saved, or null when the form was left.</param>
    public FormPane(MainWindow w, string kind, string id, Action<string?> done)
    {
        _w = w; _kind = kind; _id = id; _done = done;
        RowDefinitions.Add(new RowDefinition { Height = GridLength.Auto });
        RowDefinitions.Add(new RowDefinition { Height = new GridLength(1, GridUnitType.Star) });

        var head = new Grid { Padding = new Thickness(18, 16, 14, 12), ColumnSpacing = 12 };
        head.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        head.ColumnDefinitions.Add(new ColumnDefinition());
        head.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        head.Children.Add(Kit.Tile(Kit.Glyph(kind == "recovery" ? "codes" : kind), Kit.Solid(kind == "recovery" ? "codes" : kind), 36));
        SetColumn(_title, 1);
        head.Children.Add(_title);
        _save = Kit.Btn("Save", Kit.G.Check, true, () => _ = Save());
        var acts = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 6 };
        acts.Children.Add(Kit.Btn("Cancel", null, false, () => _done(null)));
        acts.Children.Add(_save);
        SetColumn(acts, 2);
        head.Children.Add(acts);
        Children.Add(head);

        _scroll = new ScrollViewer { Content = _fields, VerticalScrollBarVisibility = ScrollBarVisibility.Auto };
        SetRow(_scroll, 1);
        Children.Add(_scroll);

        var save = new KeyboardAccelerator { Key = Windows.System.VirtualKey.S, Modifiers = Windows.System.VirtualKeyModifiers.Control };
        save.Invoked += (sender, e) => { e.Handled = true; var saving = Save(); };
        KeyboardAccelerators.Add(save);
        _ = Load();
    }

    private async Task Load()
    {
        _fields.Children.Add(new ProgressRing { IsActive = true, Width = 24, Height = 24, Foreground = new SolidColorBrush(Kit.Accent), Margin = new Thickness(0, 40, 0, 0) });
        JsonObject? form;
        try { form = await _w.Engine!.Call("form", new { kind = _kind, id = _id }) as JsonObject; }
        catch (EngineException e) { _fields.Children.Clear(); _fields.Children.Add(Problem(e.Message)); _save.IsEnabled = false; return; }
        _fields.Children.Clear();
        if (form == null) return;
        _title.Text = form["title"]?.GetValue<string>() ?? "";
        _error.Margin = new Thickness(18, 0, 18, 8);
        _fields.Children.Add(_error);

        // What's always asked comes first; the rarer groups fold away under it.
        var main = new StackPanel();
        _fields.Children.Add(main);
        StackPanel into = main;
        var group = "";
        FrameworkElement? first = null;
        foreach (var f in (form["fields"] as JsonArray)?.OfType<JsonObject>() ?? [])
        {
            var g = f["group"]?.GetValue<string>() ?? "";
            if (g != group)
            {
                group = g;
                into = g.Length == 0 ? main : Group(g, (form["fields"] as JsonArray)!.OfType<JsonObject>().Where(x => (x["group"]?.GetValue<string>() ?? "") == g).Any(Filled));
            }
            var (row, focus) = Field(f);
            into.Children.Add(row);
            first ??= focus;
        }
        // A new item starts with the caret in its first box.
        if (_id.Length == 0 && first is Control c) c.Focus(FocusState.Programmatic);
    }

    private static bool Filled(JsonObject f) => f["value"] switch
    {
        JsonArray a => a.Count > 0,
        JsonValue v when v.TryGetValue<bool>(out var b) => b,
        JsonValue v when v.TryGetValue<string>(out var s) => s.Length > 0 && f["type"]?.GetValue<string>() is not ("choice" or "number"),
        _ => false,
    };

    /// <summary>The rarer fields under one heading, folded away until one of them holds something.</summary>
    private StackPanel Group(string name, bool open)
    {
        var inside = new StackPanel { Visibility = open ? Visibility.Visible : Visibility.Collapsed };
        var chevron = Kit.Icon(open ? "\uE70D" : "\uE76C", 11, Kit.Faint);
        var row = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8 };
        row.Children.Add(Kit.Caps(name));
        row.Children.Add(chevron);
        var b = new Button
        {
            Content = row, Background = new SolidColorBrush(Microsoft.UI.Colors.Transparent), BorderThickness = new Thickness(0), Padding = new Thickness(8, 6, 8, 6),
            Margin = new Thickness(10, 12, 10, 0), CornerRadius = new CornerRadius(8),
        };
        Microsoft.UI.Xaml.Automation.AutomationProperties.SetName(b, name);
        b.Click += (_, _) =>
        {
            var show = inside.Visibility != Visibility.Visible;
            inside.Visibility = show ? Visibility.Visible : Visibility.Collapsed;
            chevron.Glyph = show ? "\uE70D" : "\uE76C";
        };
        _fields.Children.Add(b);
        _fields.Children.Add(inside);
        return inside;
    }

    private static readonly Thickness Gap = new(18, 6, 18, 6);

    private (FrameworkElement Row, FrameworkElement? Focus) Field(JsonObject f)
    {
        var k = f["k"]!.GetValue<string>();
        var label = f["label"]?.GetValue<string>() ?? "";
        var type = f["type"]?.GetValue<string>() ?? "text";
        var mono = f["mono"]?.GetValue<bool>() == true;
        var hint = f["hint"]?.GetValue<string>() ?? "";
        var text = f["value"] is JsonValue jv && jv.TryGetValue<string>(out var str) ? str : "";
        switch (type)
        {
            case "check":
            {
                var (row, sw) = Sheets.Toggle(label, f["value"] is JsonValue b && b.TryGetValue<bool>(out var on) && on);
                row.Margin = Gap;
                _reads.Add((k, () => JsonValue.Create(sw.IsOn)));
                return (row, null);
            }
            case "choice":
            {
                var options = (f["options"] as JsonArray)?.OfType<JsonObject>().Select(o => (o["v"]!.GetValue<string>(), o["l"]!.GetValue<string>())) ?? [];
                var c = Sheets.Choice(options, text);
                _reads.Add((k, () => JsonValue.Create(Sheets.Chosen(c))));
                return (Wrap(label, c), null);
            }
            case "secret":
            {
                var p = Sheets.Secret(hint, text);
                p.FontFamily = Kit.Mono;
                _reads.Add((k, () => JsonValue.Create(p.Password)));
                return (Wrap(label, p), p);
            }
            case "multi":
            {
                var (box, host) = Lines(text, mono, hint);
                _reads.Add((k, () => JsonValue.Create(box.Text.Replace("\r\n", "\n").Replace('\r', '\n'))));
                return (Wrap(label, host), box);
            }
            case "rows":
            {
                var rows = new RowsEditor(f);
                _reads.Add((k, rows.Read));
                return (Wrap(label, rows), null);
            }
            case "file":
            {
                var box = Sheets.Box(hint, text);
                box.IsReadOnly = true;
                var g = new Grid { ColumnSpacing = 8 };
                g.ColumnDefinitions.Add(new ColumnDefinition());
                g.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
                g.Children.Add(box);
                var pick = Kit.Btn("Choose", Kit.G.Open, false, async () =>
                {
                    var picker = new Windows.Storage.Pickers.FileOpenPicker();
                    WinRT.Interop.InitializeWithWindow.Initialize(picker, WinRT.Interop.WindowNative.GetWindowHandle(_w));
                    picker.FileTypeFilter.Add("*");
                    var file = await picker.PickSingleFileAsync();
                    if (file != null) box.Text = file.Path;
                });
                pick.Height = 36;
                SetColumn(pick, 1);
                g.Children.Add(pick);
                _reads.Add((k, () => JsonValue.Create(box.Text)));
                return (Wrap(label, g), pick);
            }
            case "fixed":
                return (Wrap(label, Kit.T(text, 13.5, Kit.Semi, null, mono)), null);
            default:
            {
                var box = Sheets.Box(hint, text, mono);
                if (type == "number") box.InputScope = new InputScope { Names = { new InputScopeName(InputScopeNameValue.Number) } };
                _reads.Add((k, () => JsonValue.Create(box.Text)));
                return (Wrap(label, box), box);
            }
        }
    }

    private static StackPanel Wrap(string label, UIElement control)
    {
        var s = Sheets.Field(label, control);
        s.Margin = Gap;
        return s;
    }

    /// <summary>
    /// Several lines to type. Values and codes (monospace) get line numbers and a box about 13 lines
    /// tall that scrolls inside; notes wrap.
    /// </summary>
    private static (TextBox Box, FrameworkElement Host) Lines(string text, bool mono, string hint)
    {
        var box = new TextBox
        {
            Text = text.Replace("\r\n", "\n").Replace("\n", "\r"), AcceptsReturn = true, PlaceholderText = hint, FontSize = 13, CornerRadius = new CornerRadius(10),
            FontFamily = mono ? Kit.Mono : Kit.Font, TextWrapping = mono ? TextWrapping.NoWrap : TextWrapping.Wrap, MinHeight = mono ? 96 : 76, IsSpellCheckEnabled = !mono,
        };
        if (!mono)
        {
            box.MaxHeight = 220;
            ScrollViewer.SetVerticalScrollBarVisibility(box, ScrollBarVisibility.Auto);
            return (box, box);
        }
        box.Padding = new Thickness(8, 7, 8, 7);
        box.BorderThickness = new Thickness(0);
        box.Background = new SolidColorBrush(Microsoft.UI.Colors.Transparent);
        ScrollViewer.SetHorizontalScrollBarVisibility(box, ScrollBarVisibility.Auto);
        var numbers = new TextBlock
        {
            FontFamily = Kit.Mono, FontSize = 13, Foreground = Kit.B(Kit.Muted.Color, 0.55), TextAlignment = TextAlignment.Right, Margin = new Thickness(10, 7, 4, 7),
            VerticalAlignment = VerticalAlignment.Top, IsHitTestVisible = false,
        };
        void Count()
        {
            var n = box.Text.Count(c => c == '\r') + 1;
            numbers.Text = string.Join("\n", Enumerable.Range(1, n));
        }
        box.TextChanged += (_, _) => Count();
        Count();
        var g = new Grid();
        g.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        g.ColumnDefinitions.Add(new ColumnDefinition());
        g.Children.Add(numbers);
        SetColumn(box, 1);
        g.Children.Add(box);
        var scroll = new ScrollViewer { Content = g, MaxHeight = 13 * 17.5 + 16, VerticalScrollBarVisibility = ScrollBarVisibility.Hidden };
        return (box, new Border { Child = scroll, CornerRadius = new CornerRadius(10), Background = Kit.Glass2, BorderBrush = Kit.Line, BorderThickness = new Thickness(1) });
    }

    private static Border Problem(string text)
    {
        var row = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 10 };
        row.Children.Add(Kit.Icon(Kit.G.Warning, 15, new SolidColorBrush(Kit.Tint("danger"))));
        row.Children.Add(Kit.T(text, 13, null, Kit.Ink, wrap: true));
        return new Border
        {
            Child = row, Padding = new Thickness(14, 10, 14, 10), CornerRadius = new CornerRadius(10), Margin = new Thickness(18, 0, 18, 10),
            Background = Kit.B(Kit.Tint("danger"), 0.12), BorderBrush = Kit.B(Kit.Tint("danger"), 0.5), BorderThickness = new Thickness(1),
        };
    }

    private async Task Save()
    {
        if (!_save.IsEnabled) return;
        Sheets.Say(_error, "");
        var v = new JsonObject();
        foreach (var (k, read) in _reads) v[k] = read();
        _save.IsEnabled = false;
        try
        {
            // A keystore is opened to check its passwords, which can take a while.
            var id = (await _w.Engine!.Call("save", new JsonObject { ["kind"] = _kind, ["id"] = _id, ["v"] = v }, TimeSpan.FromSeconds(120)))?.GetValue<string>() ?? "";
            _done(id);
        }
        catch (EngineException e)
        {
            Sheets.Say(_error, e.Message);
            _scroll.ChangeView(null, 0, null);
            _save.IsEnabled = true;
        }
    }

    /// <summary>Rows of the same few boxes: the UPI ids of an app, the phones of a contact, the keys of a keystore.</summary>
    private sealed class RowsEditor : StackPanel
    {
        private readonly List<JsonObject> _cols;
        private readonly bool _fixed;
        private readonly StackPanel _rows = new() { Spacing = 6 };
        private readonly List<List<(string K, Func<string> Read)>> _reads = [];

        public RowsEditor(JsonObject f)
        {
            Spacing = 6;
            _cols = (f["cols"] as JsonArray)?.OfType<JsonObject>().ToList() ?? [];
            _fixed = f["fixed"]?.GetValue<bool>() == true;
            Children.Add(_rows);
            foreach (var r in (f["value"] as JsonArray)?.OfType<JsonObject>() ?? []) Add(r);
            if (_fixed) return;
            var add = Kit.IconBtn(Kit.G.Add, "Add " + (f["label"]?.GetValue<string>() ?? "a row").ToLowerInvariant(), () => Add(null), 32, new SolidColorBrush(Kit.Accent));
            add.Background = Kit.Glass2;
            add.HorizontalAlignment = HorizontalAlignment.Left;
            Children.Add(add);
        }

        private void Add(JsonObject? r)
        {
            var g = new Grid { ColumnSpacing = 6 };
            var reads = new List<(string, Func<string>)>();
            for (var i = 0; i < _cols.Count; i++)
            {
                var c = _cols[i];
                var k = c["k"]!.GetValue<string>();
                var value = r?[k]?.GetValue<string>() ?? "";
                var label = c["label"]?.GetValue<string>() ?? "";
                g.ColumnDefinitions.Add(new ColumnDefinition());
                FrameworkElement box;
                switch (c["type"]?.GetValue<string>())
                {
                    case "secret":
                        var p = Sheets.Secret(label, value);
                        reads.Add((k, () => p.Password));
                        box = p;
                        break;
                    case "fixed":
                        box = Kit.T(value, 13.5, Kit.Semi, null, true);
                        reads.Add((k, () => value));
                        break;
                    case "choice":
                        var pick = Sheets.Choice((c["options"] as JsonArray)?.OfType<JsonObject>().Select(o => (o["v"]!.GetValue<string>(), o["l"]!.GetValue<string>())) ?? [], value);
                        reads.Add((k, () => Sheets.Chosen(pick)));
                        box = pick;
                        break;
                    default:
                        var t = Sheets.Box(label, value, c["mono"]?.GetValue<bool>() == true);
                        reads.Add((k, () => t.Text));
                        box = t;
                        break;
                }
                Microsoft.UI.Xaml.Automation.AutomationProperties.SetName(box, label);
                SetColumn(box, i);
                g.Children.Add(box);
            }
            _reads.Add(reads);
            if (!_fixed)
            {
                g.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
                var x = Kit.IconBtn(Kit.G.Close, "Remove", () => { _rows.Children.Remove(g); _reads.Remove(reads); }, 32);
                SetColumn(x, _cols.Count);
                g.Children.Add(x);
            }
            _rows.Children.Add(g);
        }

        public JsonNode Read()
        {
            var a = new JsonArray();
            foreach (var row in _reads)
            {
                var o = new JsonObject();
                foreach (var (k, read) in row) o[k] = read();
                a.Add(o);
            }
            return a;
        }
    }
}
