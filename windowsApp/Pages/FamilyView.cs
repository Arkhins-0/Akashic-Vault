using System.Runtime.InteropServices.WindowsRuntime;
using System.Text.Json.Nodes;
using System.Text.RegularExpressions;
using Akashic.Engine;
using Akashic.Ui;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Input;
using Microsoft.UI.Xaml.Media;
using Microsoft.UI.Xaml.Media.Imaging;
using Windows.Foundation;
using Windows.Storage.Streams;
using Shape = Microsoft.UI.Xaml.Shapes;

namespace Akashic.Pages;

/// <summary>
/// Yggdrasil: the family as a map to drag and zoom, with the chosen person beside it. The engine
/// lays the tree out (the same layout as the phone's); this draws its cards and lines, and sends
/// back what changes.
/// </summary>
public sealed class FamilyView : View
{
    private const double Top = 19, Ring = 3;

    private readonly Grid _host = new() { Background = new SolidColorBrush(Microsoft.UI.Colors.Transparent) };
    private readonly Canvas _canvas = new() { HorizontalAlignment = HorizontalAlignment.Left, VerticalAlignment = VerticalAlignment.Top };
    private readonly CompositeTransform _move = new();
    private readonly Canvas _mini = new() { IsHitTestVisible = false };
    private readonly Border _miniBox;
    private readonly StackPanel _ties = new() { Orientation = Orientation.Horizontal, Spacing = 6 };
    // The strip's scroller is made once: a new one each redraw would be given a strip the last one still holds.
    private ScrollViewer? _tiesScroll;
    private readonly Grid _side = new();
    private readonly Border _sidePane;
    private readonly TextBlock _count;
    private readonly Button _undo, _tidy;
    // Each tree's ground on the map, and the tree whose tab is pressed: dragged from there, its ground follows the pointer.
    private readonly Dictionary<string, Border> _grounds = [];
    private string? _lift;
    private readonly Dictionary<string, Border> _rings = [];
    private readonly Dictionary<string, (long Stamp, JsonObject Face)> _photos = [];
    private JsonObject _map = new();
    private List<JsonObject> _nodes = [];
    private string? _select;
    private bool _placed;
    private bool _pressed, _dragging;
    private Point _down;
    private (double X, double Y) _from;
    private readonly FrameworkElement[] _tools;

    public FamilyView(MainWindow w, string? select) : base(w)
    {
        _select = select;
        ColumnDefinitions.Add(new ColumnDefinition());
        ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });

        _undo = Kit.IconBtn(Kit.G.Undo, "Undo the last change", () => _ = Undo());
        _undo.Visibility = Visibility.Collapsed;
        _tidy = Kit.IconBtn("\uF0E2", "Tidy the trees", () => _ = Tidy());
        _tidy.Visibility = Visibility.Collapsed;
        _tools =
        [
            Kit.IconBtn(Kit.G.ZoomOut, "Smaller", () => ZoomAt(Middle(), 1 / 1.25)),
            Kit.IconBtn(Kit.G.ZoomIn, "Larger", () => ZoomAt(Middle(), 1.25)),
            Kit.IconBtn(Kit.G.Fit, "The whole tree", Fit),
            Kit.IconBtn(Kit.G.Target, "Back to me", () => Centre(_map["me"]?.GetValue<string>() ?? "", 1)),
            Kit.Btn("New tree", Kit.G.Add, false, () => Add("ALONE", null, true)),
        ];
        var (pane, inside, count) = Pane("Yggdrasil", "", [_undo, _tidy, .. _tools]);
        _count = count;
        SetRow(_host, 1);
        inside.Children.Add(_host);
        Children.Add(pane);

        _canvas.RenderTransform = _move;
        _miniBox = new Border
        {
            Child = _mini, Padding = new Thickness(6), CornerRadius = new CornerRadius(12), Background = Kit.Glass2, BorderBrush = Kit.Line, BorderThickness = new Thickness(1),
            HorizontalAlignment = HorizontalAlignment.Right, VerticalAlignment = VerticalAlignment.Bottom, Margin = new Thickness(0, 0, 14, 14),
        };
        _miniBox.Tapped += (_, e) => MiniTap(e.GetPosition(_mini));

        _sidePane = Kit.Card(_side, 0);
        _sidePane.Width = 340;
        _sidePane.Margin = new Thickness(12, 0, 0, 0);
        _sidePane.Visibility = Visibility.Collapsed;
        SetColumn(_sidePane, 1);
        Children.Add(_sidePane);

        _host.SizeChanged += (_, e) =>
        {
            _host.Clip = new RectangleGeometry { Rect = new Rect(0, 0, e.NewSize.Width, e.NewSize.Height) };
            if (!_placed) Place(); else Mini();
        };
        // Cards are buttons, which keep their own presses: the map hears them too, so a drag can start on a card.
        _host.AddHandler(PointerPressedEvent, new PointerEventHandler(Pressed), true);
        _host.AddHandler(PointerMovedEvent, new PointerEventHandler(Moved), true);
        _host.AddHandler(PointerReleasedEvent, new PointerEventHandler(Released), true);
        _host.PointerCaptureLost += (_, _) => { _pressed = false; _dragging = false; Settle(); };
        _host.PointerWheelChanged += (_, e) =>
        {
            var p = e.GetCurrentPoint(_host);
            ZoomAt(p.Position, p.Properties.MouseWheelDelta > 0 ? 1.12 : 1 / 1.12);
            e.Handled = true;
        };
    }

    // ---- dragging and zooming ----

    private void Pressed(object s, PointerRoutedEventArgs e)
    {
        if (_map["empty"]?.GetValue<bool>() != false) return;
        _down = e.GetCurrentPoint(_host).Position;
        _from = (_move.TranslateX, _move.TranslateY);
        _pressed = true;
        _dragging = false;
    }

    private void Moved(object s, PointerRoutedEventArgs e)
    {
        if (!_pressed) return;
        var p = e.GetCurrentPoint(_host);
        if (!p.IsInContact) { _pressed = false; return; }
        var dx = p.Position.X - _down.X;
        var dy = p.Position.Y - _down.Y;
        if (!_dragging)
        {
            if (Math.Abs(dx) + Math.Abs(dy) < 6) return;
            _dragging = true;
            _host.CapturePointer(e.Pointer);
            if (_lift != null && _grounds.TryGetValue(_lift, out var lifted)) lifted.BorderThickness = new Thickness(2.5);
        }
        // A tree held by its tab: its ground goes with the pointer, and the map stays.
        if (_lift != null && _grounds.TryGetValue(_lift, out var ground))
        {
            ground.RenderTransform = new TranslateTransform { X = dx / _move.ScaleX, Y = dy / _move.ScaleX };
            return;
        }
        _move.TranslateX = _from.X + dx;
        _move.TranslateY = _from.Y + dy;
        Mini();
    }

    private void Released(object s, PointerRoutedEventArgs e)
    {
        var lift = _lift;
        var dropped = _dragging && lift != null;
        var at = e.GetCurrentPoint(_host).Position;
        if (_dragging) _host.ReleasePointerCapture(e.Pointer);
        _pressed = false;
        _dragging = false;
        _lift = null;
        if (dropped) _ = PlaceTree(lift!, (at.X - _down.X) / _move.ScaleX, (at.Y - _down.Y) / _move.ScaleX);
    }

    /// <summary>A drag that was cut short: the tree's ground goes back where it stands.</summary>
    private void Settle()
    {
        if (_lift != null && _grounds.TryGetValue(_lift, out var g)) { g.RenderTransform = null; g.BorderThickness = new Thickness(1.5); }
        _lift = null;
    }

    private Point Middle() => new(_host.ActualWidth / 2, _host.ActualHeight / 2);

    private double W0 => _map["w"]?.GetValue<double>() ?? 0;
    private double H0 => _map["h"]?.GetValue<double>() ?? 0;
    private double Cell => _map["cell"]?.GetValue<double>() ?? 96;
    private double Photo => _map["photo"]?.GetValue<double>() ?? 60;

    /// <summary>As far out as the map goes: far enough to see the whole tree with room round it, however big it grows.</summary>
    private double Least()
    {
        if (W0 <= 0 || H0 <= 0 || _host.ActualWidth <= 0) return 0.2;
        return Math.Clamp(Math.Min((_host.ActualWidth - 40) / W0, (_host.ActualHeight - 60) / H0) * 0.6, 0.02, 0.2);
    }

    /// <summary>Zooms about a point of the window, which stays where it is.</summary>
    private void ZoomAt(Point p, double factor)
    {
        var was = _move.ScaleX;
        var now = Math.Clamp(was * factor, Least(), 2.5);
        _move.TranslateX = p.X - (p.X - _move.TranslateX) / was * now;
        _move.TranslateY = p.Y - (p.Y - _move.TranslateY) / was * now;
        _move.ScaleX = _move.ScaleY = now;
        Mini();
    }

    private void Fit()
    {
        if (W0 <= 0 || _host.ActualWidth <= 0) return;
        var s = Math.Clamp(Math.Min((_host.ActualWidth - 40) / W0, (_host.ActualHeight - 60) / H0), Least(), 1);
        _move.ScaleX = _move.ScaleY = s;
        _move.TranslateX = (_host.ActualWidth - W0 * s) / 2;
        _move.TranslateY = Math.Max(20, (_host.ActualHeight - H0 * s) / 2);
        Mini();
    }

    private void Centre(string id, double? scale = null)
    {
        var n = _nodes.FirstOrDefault(x => x["id"]!.GetValue<string>() == id);
        if (n == null) { Fit(); return; }
        var s = scale ?? _move.ScaleX;
        _move.ScaleX = _move.ScaleY = s;
        _move.TranslateX = _host.ActualWidth / 2 - (n["x"]!.GetValue<double>() + Cell / 2) * s;
        _move.TranslateY = _host.ActualHeight / 2 - (n["y"]!.GetValue<double>() + Photo / 2) * s;
        Mini();
    }

    /// <summary>The first look: the whole tree when it fits, else the part around me. Later loads leave the map where it is.</summary>
    private void Place()
    {
        if (_host.ActualWidth <= 0 || W0 <= 0) return;
        _placed = true;
        if (_select != null && _nodes.Any(n => n["id"]!.GetValue<string>() == _select)) Centre(_select, 1);
        else if (W0 + 40 <= _host.ActualWidth && H0 + 60 <= _host.ActualHeight) Fit();
        else Centre(_map["me"]?.GetValue<string>() ?? "", 1);
    }

    // ---- loading and drawing ----

    public override async Task Load()
    {
        try { _map = await Ask("family") as JsonObject ?? new JsonObject(); }
        catch (EngineException e) { _host.Children.Clear(); _host.Children.Add(Note(e.Message)); return; }
        Draw();
        if (_select != null) await ShowPerson(_select);
    }

    public override void OnEvent(string ev) { if (ev == "vault") _ = Load(); }

    private static Windows.UI.Color Gender(string g) => Kit.C(g switch { "m" => "#2563EB", "f" => "#DB2777", "t" => "#8B5CF6", _ => "#64748B" });
    private static SolidColorBrush Family => new(Kit.Tint("family"));

    private void Draw()
    {
        _host.Children.Clear();
        _canvas.Children.Clear();
        _rings.Clear();
        _grounds.Clear();
        _lift = null;
        _tidy.Visibility = ((_map["labels"] as JsonArray)?.Count ?? 0) > 1 ? Visibility.Visible : Visibility.Collapsed;
        _nodes = (_map["nodes"] as JsonArray)?.OfType<JsonObject>().ToList() ?? [];
        var none = _map["empty"]?.GetValue<bool>() != false;
        // Nothing to zoom, fit or go back to until someone is in the tree.
        foreach (var t in _tools) t.Visibility = none ? Visibility.Collapsed : Visibility.Visible;
        if (none)
        {
            _count.Text = "";
            var s = new StackPanel { Spacing = 14, HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Center };
            s.Children.Add(Empty(Kit.G.Tree, "family", "No one in the tree yet"));
            var start = Kit.Btn("Add yourself", Kit.G.Add, true, () => Add("ALONE", null, false));
            start.HorizontalAlignment = HorizontalAlignment.Center;
            s.Children.Add(start);
            _host.Children.Add(s);
            return;
        }
        var ties = (_map["ties"] as JsonArray)?.OfType<JsonObject>().ToList() ?? [];
        var people = _nodes.Count + ties.Count;
        _count.Text = people == 1 ? "1 person" : $"{people} people";
        _canvas.Width = W0;
        _canvas.Height = H0;
        // Each tree's ground: a soft field of its colour behind it, so two trees read apart wherever they stand.
        foreach (var g in (_map["grounds"] as JsonArray)?.OfType<JsonObject>() ?? [])
        {
            var colour = Kit.C(g["colour"]?.GetValue<string>() ?? "#B45309");
            var ground = new Border
            {
                Width = g["w"]!.GetValue<double>(), Height = g["h"]!.GetValue<double>(), CornerRadius = new CornerRadius(26),
                Background = Kit.B(colour, 0.075), BorderBrush = Kit.B(colour, 0.4), BorderThickness = new Thickness(1.5), IsHitTestVisible = false,
            };
            Canvas.SetLeft(ground, g["x"]!.GetValue<double>());
            Canvas.SetTop(ground, g["y"]!.GetValue<double>());
            _canvas.Children.Add(ground);
            _grounds[g["tree"]?.GetValue<string>() ?? ""] = ground;
        }

        var line = Kit.B(Kit.Muted.Color, 0.5);
        var accent = new SolidColorBrush(Kit.Accent);
        Path(_map["grey"]?.GetValue<string>(), line, 2);
        Path(_map["faint"]?.GetValue<string>(), Kit.B(Kit.Muted.Color, 0.3), 2, true);
        var wed = (_map["wed"] as JsonArray)?.OfType<JsonObject>().ToList() ?? [];
        foreach (var x in wed.Where(x => x["mine"]?.GetValue<bool>() != true)) Path(x["d"]?.GetValue<string>(), Kit.B(Kit.Tint("family"), 0.85), 2, x["ended"]?.GetValue<bool>() == true);
        // My own line of the family, over the rest.
        Path(_map["mine"]?.GetValue<string>(), accent, 2.5);
        foreach (var x in wed.Where(x => x["mine"]?.GetValue<bool>() == true)) Path(x["d"]?.GetValue<string>(), accent, 2.5, x["ended"]?.GetValue<bool>() == true);
        foreach (var d in (_map["dots"] as JsonArray)?.OfType<JsonObject>() ?? [])
        {
            var dot = new Shape.Ellipse { Width = 7, Height = 7, Fill = d["mine"]?.GetValue<bool>() == true ? accent : Kit.B(Kit.Muted.Color, 0.8), IsHitTestVisible = false };
            Canvas.SetLeft(dot, d["x"]!.GetValue<double>() - 3.5);
            Canvas.SetTop(dot, d["y"]!.GetValue<double>() - 3.5);
            _canvas.Children.Add(dot);
        }
        foreach (var m in (_map["marks"] as JsonArray)?.OfType<JsonObject>() ?? [])
        {
            // Where a marriage ended or the two live apart: a small mark on its line.
            var ended = m["ended"]?.GetValue<bool>() == true;
            var mark = new Border
            {
                Width = 18, Height = 18, CornerRadius = new CornerRadius(9), Background = Kit.B(Kit.Dark ? "#1A1F33" : "#FFFFFF"), BorderBrush = Kit.B(Kit.Tint(ended ? "danger" : "keys")), BorderThickness = new Thickness(1.5),
                Child = Kit.Icon(ended ? Kit.G.Close : "\uE769", 8, Kit.B(Kit.Tint(ended ? "danger" : "keys"))),
            };
            ToolTipService.SetToolTip(mark, m["title"]?.GetValue<string>() ?? "");
            Canvas.SetLeft(mark, m["x"]!.GetValue<double>() - 9);
            Canvas.SetTop(mark, m["y"]!.GetValue<double>() - 9);
            _canvas.Children.Add(mark);
        }
        // Each tree's name on a tab at the top of its ground, in its colour: a click names and colours it, and with
        // more than one tree a drag from it moves the whole tree.
        var labels = (_map["labels"] as JsonArray)?.OfType<JsonObject>().ToList() ?? [];
        foreach (var l in labels)
        {
            var tree = l["tree"]?.GetValue<string>() ?? "";
            var name = l["name"]?.GetValue<string>() ?? "";
            var colour = Kit.C(l["colour"]?.GetValue<string>() ?? "#B45309");
            var ink = Kit.B(Kit.Dark ? Windows.UI.Color.FromArgb(255, (byte)(colour.R + (255 - colour.R) * 0.5), (byte)(colour.G + (255 - colour.G) * 0.5), (byte)(colour.B + (255 - colour.B) * 0.5)) : colour);
            var row = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 6 };
            if (labels.Count > 1)
            {
                // The grip: six dots, the sign of something that can be dragged.
                var grip = new Canvas { Width = 7, Height = 12, VerticalAlignment = VerticalAlignment.Center, Opacity = 0.75 };
                for (var i = 0; i < 6; i++)
                {
                    var dot = new Shape.Ellipse { Width = 2.5, Height = 2.5, Fill = ink };
                    Canvas.SetLeft(dot, i % 2 * 4.5);
                    Canvas.SetTop(dot, i / 2 * 4.5);
                    grip.Children.Add(dot);
                }
                row.Children.Add(grip);
            }
            row.Children.Add(Kit.T(name, 13, Kit.Heavy, ink));
            var b = new Button { Content = row, Padding = new Thickness(9, 4, 11, 5), CornerRadius = new CornerRadius(10), BorderThickness = new Thickness(0) };
            Fill(b, Kit.B(colour, Kit.Dark ? 0.3 : 0.16));
            Microsoft.UI.Xaml.Automation.AutomationProperties.SetName(b, name);
            var others = labels.Where(o => o != l).Select(o => (Tree: o["tree"]?.GetValue<string>() ?? "", Name: o["name"]?.GetValue<string>() ?? "")).ToList();
            b.Click += (_, _) => TreeSheet(l, others);
            if (labels.Count > 1) b.AddHandler(PointerPressedEvent, new PointerEventHandler((_, _) => _lift = tree), true);
            Canvas.SetLeft(b, l["x"]!.GetValue<double>());
            Canvas.SetTop(b, l["y"]!.GetValue<double>());
            _canvas.Children.Add(b);
        }
        foreach (var n in _nodes) _canvas.Children.Add(Node(n));
        _host.Children.Add(_canvas);

        _ties.Children.Clear();
        foreach (var t in ties)
        {
            var id = t["id"]!.GetValue<string>();
            var of = t["of"]?.GetValue<string>() ?? "";
            var words = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 6 };
            words.Children.Add(Kit.T(t["name"]?.GetValue<string>() ?? "", 12.5, Kit.Bold));
            var tie = t["tie"]?.GetValue<string>() ?? "";
            if (tie.Length > 0) words.Children.Add(Kit.T(of.Length > 0 ? $"{tie} of {of}" : tie, 12, null, Kit.Muted));
            var chip = new Button { Content = words, Padding = new Thickness(10, 5, 10, 6), CornerRadius = new CornerRadius(10), Background = Kit.Glass2, BorderBrush = Kit.Line };
            chip.Click += (_, _) => _ = Select(id);
            _ties.Children.Add(chip);
        }
        _tiesScroll ??= new ScrollViewer
        {
            Content = _ties, HorizontalScrollMode = ScrollMode.Auto, HorizontalScrollBarVisibility = ScrollBarVisibility.Hidden, VerticalScrollBarVisibility = ScrollBarVisibility.Disabled,
            HorizontalAlignment = HorizontalAlignment.Left, VerticalAlignment = VerticalAlignment.Bottom, Margin = new Thickness(14, 0, 200, 14),
        };
        _host.Children.Add(_tiesScroll);
        _host.Children.Add(_miniBox);
        if (!_placed) Place(); else Mini();
    }

    private void Path(string? d, Brush stroke, double width, bool dashed = false)
    {
        if (string.IsNullOrEmpty(d)) return;
        try
        {
            var p = new Shape.Path
            {
                Data = (Geometry)Microsoft.UI.Xaml.Markup.XamlBindingHelper.ConvertValue(typeof(Geometry), d), Stroke = stroke, StrokeThickness = width,
                StrokeLineJoin = PenLineJoin.Round, StrokeStartLineCap = PenLineCap.Round, StrokeEndLineCap = PenLineCap.Round, IsHitTestVisible = false,
            };
            if (dashed) p.StrokeDashArray = [3, 2.5];
            _canvas.Children.Add(p);
        }
        catch (Exception) { /* a line WinUI can't read: the cards still stand */ }
    }

    /// <summary>One person on the map: their face, their place in the family above it, their age on it, their name and who they are to me under it.</summary>
    private Button Node(JsonObject n)
    {
        var id = n["id"]!.GetValue<string>();
        var me = n["me"]?.GetValue<bool>() == true;
        var mine = n["line"]?.GetValue<bool>() == true;
        var known = n["known"]?.GetValue<bool>() != false;
        var name = n["name"]?.GetValue<string>() ?? "";
        var g = new Grid { Width = Cell, Height = Top + Photo + 52 };

        var above = n["above"]?.GetValue<string>() ?? "";
        if (above.Length > 0)
            g.Children.Add(Pill(above, 9, mine ? new SolidColorBrush(Kit.Accent) : Family, new Thickness(0, 1, 0, 0)));

        var face = Face(n["gender"]?.GetValue<string>() ?? "", known, Photo);
        if (n["died"]?.GetValue<bool>() == true) face.Opacity = 0.55;
        var ring = new Border
        {
            Child = face, Width = Photo + Ring * 2, Height = Photo + Ring * 2, CornerRadius = new CornerRadius((Photo + Ring * 2) * 0.3), BorderThickness = new Thickness(Ring - 0.5), Padding = new Thickness(0.5),
            HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Top, Margin = new Thickness(0, Top - Ring, 0, 0),
        };
        _rings[id] = ring;
        ring.Tag = me;
        RingOf(id);
        g.Children.Add(ring);
        if (n["photo"]?.GetValue<bool>() == true) _ = Picture(id, n["stamp"]?.GetValue<long>() ?? 0, face, Photo);

        var age = n["age"]?.GetValue<string>() ?? "";
        var letter = (n["gender"]?.GetValue<string>() ?? "") switch { "m" => "M", "f" => "F", "t" => "T", _ => "" };
        if (age.Length > 0 || letter.Length > 0)
        {
            var row = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 2 };
            if (age.Length > 0) row.Children.Add(Kit.T(age.Trim(), 10, Kit.Heavy));
            if (letter.Length > 0) row.Children.Add(Kit.T(letter, 10, Kit.Heavy, new SolidColorBrush(Gender(n["gender"]!.GetValue<string>()))));
            g.Children.Add(Pill(row, new Thickness(0, Top + Photo - 9, 0, 0)));
        }

        var label = Kit.T(name, 14, Kit.Bold, known ? Kit.Ink : Kit.Muted);
        label.HorizontalAlignment = HorizontalAlignment.Center;
        label.VerticalAlignment = VerticalAlignment.Top;
        label.Margin = new Thickness(0, Top + Photo + 11, 0, 0);
        g.Children.Add(label);
        var rel = Kit.T(n["rel"]?.GetValue<string>() ?? "", 11, Kit.Bold, mine ? new SolidColorBrush(Kit.Accent) : Family);
        rel.HorizontalAlignment = HorizontalAlignment.Center;
        rel.VerticalAlignment = VerticalAlignment.Top;
        rel.Margin = new Thickness(0, Top + Photo + 30, 0, 0);
        g.Children.Add(rel);

        var b = new Button
        {
            Content = g, Padding = new Thickness(0), Width = Cell, Height = g.Height, Background = new SolidColorBrush(Microsoft.UI.Colors.Transparent), BorderThickness = new Thickness(0),
            CornerRadius = new CornerRadius(14), VerticalContentAlignment = VerticalAlignment.Top,
        };
        Microsoft.UI.Xaml.Automation.AutomationProperties.SetName(b, name);
        b.Click += (_, _) => _ = Select(id);
        Canvas.SetLeft(b, n["x"]!.GetValue<double>());
        Canvas.SetTop(b, n["y"]!.GetValue<double>() - Top);
        return b;
    }

    private static Border Pill(string text, double size, Brush ink, Thickness margin) => Pill(Kit.T(text, size, Kit.Heavy, ink), margin);

    private static Border Pill(UIElement child, Thickness margin) => new()
    {
        Child = child, Padding = new Thickness(6, 1, 6, 2), CornerRadius = new CornerRadius(9), Background = Kit.B(Kit.Dark ? "#1A1F33" : "#FFFFFF"), BorderBrush = Kit.Line, BorderThickness = new Thickness(1),
        HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Top, Margin = margin,
    };

    /// <summary>A face before its photo arrives, or for good when there is none: a figure on the person's colour, "?" for someone not known.</summary>
    private static Border Face(string gender, bool known, double size)
    {
        var b = new Border { Width = size, Height = size, CornerRadius = new CornerRadius(size * 0.3) };
        if (!known)
        {
            b.Background = Kit.Glass2;
            b.BorderBrush = Kit.Line;
            b.BorderThickness = new Thickness(1);
            var q = Kit.T("?", size * 0.4, Kit.Heavy, Kit.Faint);
            q.HorizontalAlignment = HorizontalAlignment.Center;
            b.Child = q;
            return b;
        }
        b.Background = new SolidColorBrush(Gender(gender));
        if (Kit.Mark("M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8zm0 2c-2.7 0-8 1.3-8 4v1a1 1 0 0 0 1 1h14a1 1 0 0 0 1-1v-1c0-2.7-5.3-4-8-4z", size * 0.6) is { } figure)
        {
            figure.Fill = Kit.B("#FFFFFF");
            b.Child = figure;
        }
        return b;
    }

    /// <summary>The photo the map shows, cut to the square the phone chose for it.</summary>
    private async Task Picture(string id, long stamp, Border face, double size)
    {
        try
        {
            if (!_photos.TryGetValue(id, out var kept) || kept.Stamp != stamp)
            {
                if (await Ask("face", new { id }) is not JsonObject f) return;
                kept = (stamp, f);
                _photos[id] = kept;
            }
            var data = kept.Face["data"]?.GetValue<string>() ?? "";
            if (data.StartsWith("data:", StringComparison.Ordinal)) data = data[(data.IndexOf(',') + 1)..];
            var bytes = Convert.FromBase64String(data);
            var stream = new InMemoryRandomAccessStream();
            await stream.WriteAsync(bytes.AsBuffer());
            stream.Seek(0);
            var bmp = new BitmapImage();
            await bmp.SetSourceAsync(stream);
            double pw = bmp.PixelWidth, ph = bmp.PixelHeight;
            if (pw <= 0 || ph <= 0) return;
            var shortest = Math.Min(pw, ph);
            var left = kept.Face["left"]?.GetValue<double>() ?? (pw - shortest) / 2 / pw;
            var top = kept.Face["top"]?.GetValue<double>() ?? (ph - shortest) / 2 / ph;
            var side = Math.Clamp((kept.Face["side"]?.GetValue<double>() ?? 1) * shortest, 1, shortest);
            var k = size / side;
            var img = new Image { Source = bmp, Width = pw * k, Height = ph * k, Stretch = Stretch.Fill };
            var cut = new Canvas { Width = size, Height = size, Clip = new RectangleGeometry { Rect = new Rect(0, 0, size, size) } };
            Canvas.SetLeft(img, -left * pw * k);
            Canvas.SetTop(img, -top * ph * k);
            cut.Children.Add(img);
            face.Background = null;
            face.BorderThickness = new Thickness(0);
            face.Child = cut;
        }
        catch (Exception) { /* a photo that can't be read: the figure stays */ }
    }

    private void RingOf(string id)
    {
        if (!_rings.TryGetValue(id, out var ring)) return;
        var me = ring.Tag is true;
        ring.BorderBrush = id == _select ? Kit.Ink : me ? new SolidColorBrush(Kit.Accent) : new SolidColorBrush(Microsoft.UI.Colors.Transparent);
    }

    // ---- the small map ----

    private double _miniScale = 1;

    private void Mini()
    {
        _mini.Children.Clear();
        if (W0 <= 0 || H0 <= 0 || _nodes.Count < 8) { _miniBox.Visibility = Visibility.Collapsed; return; }
        _miniBox.Visibility = Visibility.Visible;
        _miniScale = Math.Min(170 / W0, 100 / H0);
        _mini.Width = W0 * _miniScale;
        _mini.Height = H0 * _miniScale;
        foreach (var n in _nodes)
        {
            var dot = new Shape.Rectangle { Width = 4, Height = 4, RadiusX = 1.2, RadiusY = 1.2, Fill = n["line"]?.GetValue<bool>() == true ? new SolidColorBrush(Kit.Accent) : Kit.Faint };
            Canvas.SetLeft(dot, (n["x"]!.GetValue<double>() + Cell / 2) * _miniScale - 2);
            Canvas.SetTop(dot, (n["y"]!.GetValue<double>() + Photo / 2) * _miniScale - 2);
            _mini.Children.Add(dot);
        }
        // The part of the tree in view.
        var s = _move.ScaleX;
        var x0 = Math.Clamp(-_move.TranslateX / s, 0, W0);
        var y0 = Math.Clamp(-_move.TranslateY / s, 0, H0);
        var x1 = Math.Clamp((_host.ActualWidth - _move.TranslateX) / s, 0, W0);
        var y1 = Math.Clamp((_host.ActualHeight - _move.TranslateY) / s, 0, H0);
        if (x1 <= x0 || y1 <= y0) return;
        var view = new Shape.Rectangle { Width = (x1 - x0) * _miniScale, Height = (y1 - y0) * _miniScale, RadiusX = 3, RadiusY = 3, Stroke = Kit.Ink, StrokeThickness = 1.2, Fill = Kit.B(Kit.Ink.Color, 0.08) };
        Canvas.SetLeft(view, x0 * _miniScale);
        Canvas.SetTop(view, y0 * _miniScale);
        _mini.Children.Add(view);
    }

    private void MiniTap(Point p)
    {
        if (_miniScale <= 0) return;
        var s = _move.ScaleX;
        _move.TranslateX = _host.ActualWidth / 2 - p.X / _miniScale * s;
        _move.TranslateY = _host.ActualHeight / 2 - p.Y / _miniScale * s;
        Mini();
    }

    // ---- the person beside the map ----

    private async Task Select(string? id)
    {
        var was = _select;
        _select = id;
        if (was != null) RingOf(was);
        if (id == null) { _sidePane.Visibility = Visibility.Collapsed; _side.Children.Clear(); return; }
        RingOf(id);
        await ShowPerson(id);
    }

    private async Task ShowPerson(string id)
    {
        JsonObject? p;
        try { p = await Ask("person", new { id }) as JsonObject; }
        catch (EngineException e) { W.Say(e.Message); return; }
        if (_select != id) return;
        // Taken out since: nothing to show beside the map.
        if (p == null) { await Select(null); return; }
        _sidePane.Visibility = Visibility.Visible;
        _side.Children.Clear();
        var name = p["shown"]?.GetValue<string>() ?? "";
        var s = new StackPanel { Padding = new Thickness(0, 0, 0, 16) };

        var head = new Grid { Padding = new Thickness(16, 16, 8, 12), ColumnSpacing = 12 };
        head.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        head.ColumnDefinitions.Add(new ColumnDefinition());
        head.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        var face = Face(p["gender"]?.GetValue<string>() ?? "", p["known"]?.GetValue<bool>() != false, 56);
        if (p["photo"]?.GetValue<bool>() == true) _ = Picture(id, p["stamp"]?.GetValue<long>() ?? 0, face, 56);
        head.Children.Add(face);
        var names = new StackPanel { VerticalAlignment = VerticalAlignment.Center };
        names.Children.Add(Kit.T(name, 17, Kit.Heavy));
        var rel = p["rel"]?.GetValue<string>() ?? "";
        if (rel.Length > 0) names.Children.Add(Kit.T(rel, 12.5, Kit.Bold, Family));
        SetColumn(names, 1);
        head.Children.Add(names);
        var acts = new StackPanel { Orientation = Orientation.Horizontal, VerticalAlignment = VerticalAlignment.Top };
        acts.Children.Add(Kit.IconBtn(Kit.G.Edit, "Edit", () => Edit(p), 30));
        var removal = p["removal"] as JsonObject;
        acts.Children.Add(Kit.IconBtn(Kit.G.Bin, "Take out", () => Sheets.Confirm(W, removal?["title"]?.GetValue<string>() ?? "Take out?", removal?["body"]?.GetValue<string>() ?? "",
            removal?["holds"]?.GetValue<bool>() == true ? "" : removal?["confirm"]?.GetValue<string>() ?? "Take out",
            () => Change("personRemove", new { id })), 30, new SolidColorBrush(Kit.Tint("danger"))));
        acts.Children.Add(Kit.IconBtn(Kit.G.Close, "Close", () => _ = Select(null), 30));
        SetColumn(acts, 2);
        head.Children.Add(acts);
        s.Children.Add(head);

        var way = p["way"]?.GetValue<string>() ?? "";
        var facts = (p["facts"] as JsonArray)?.Select(x => x?.GetValue<string>() ?? "").Where(x => x.Length > 0).ToList() ?? [];
        if (way.Length > 0 && !string.Equals(way, rel, StringComparison.OrdinalIgnoreCase)) facts.Insert(0, way);
        if (facts.Count > 0)
        {
            var box = new StackPanel { Spacing = 3 };
            foreach (var f in facts) box.Children.Add(Kit.T(f, 13, null, Kit.Ink, wrap: true));
            s.Children.Add(Block(box));
        }
        var notes = p["notes"]?.GetValue<string>() ?? "";
        if (notes.Length > 0) s.Children.Add(Block(Kit.T(notes, 13, null, Kit.Ink, wrap: true)));

        var spouses = (p["spouses"] as JsonArray)?.OfType<JsonObject>().ToList() ?? [];
        if (p["kin"]?.GetValue<bool>() != false)
        {
            s.Children.Add(Heading("Add"));
            if ((p["parents"]?.GetValue<int>() ?? 0) < 2) s.Children.Add(Row(Kit.G.Add, "Parent", "", () => Add("PARENT", p, false)));
            s.Children.Add(Row(Kit.G.Add, "Husband or wife", "", () => Add("SPOUSE", p, false)));
            s.Children.Add(Row(Kit.G.Add, "Child", "", () => Add("CHILD", p, false)));
            s.Children.Add(Row(Kit.G.Add, "Brother or sister", "", () => Add("SIBLING", p, false)));
        }
        if (spouses.Count > 0)
        {
            s.Children.Add(Heading("Married to"));
            foreach (var m in spouses)
            {
                var state = m["state"]?.GetValue<string>() switch { "sep" => "Living apart", "div" => "Divorced", _ => "Married" };
                var years = m["years"]?.GetValue<string>() ?? "";
                s.Children.Add(Row(Kit.G.Heart, m["name"]?.GetValue<string>() ?? "", years.Length > 0 ? $"{state} · {years}" : state, () => Marriage(p, m)));
            }
        }
        var links = (p["links"] as JsonArray)?.OfType<JsonObject>().ToList() ?? [];
        if (links.Count > 0)
        {
            s.Children.Add(Heading("Ties"));
            foreach (var l in links)
            {
                var other = l["id"]!.GetValue<string>();
                var otherName = l["name"]?.GetValue<string>() ?? "";
                var how = l["link"]?.GetValue<string>() switch { "SPOUSE" => "Husband or wife", "PARENT" => "Parent", "CHILD" => "Child", var x => x ?? "" };
                // A tie that was never true can be undone; the two people stay.
                var unlink = Kit.IconBtn(Kit.G.Unlink, "Undo this tie", () => Sheets.Confirm(W, "Undo this tie?", $"{name} and {otherName} both stay in the tree.", "Undo tie",
                    () => Change("personDisconnect", new { a = id, b = other })), 30);
                s.Children.Add(Row(Kit.G.Person, otherName, how, () => { _ = Select(other); Centre(other); }, unlink));
            }
        }
        _side.Children.Add(new ScrollViewer { Content = s, VerticalScrollBarVisibility = ScrollBarVisibility.Auto });
    }

    private static TextBlock Heading(string text)
    {
        var t = Kit.Caps(text);
        t.Margin = new Thickness(18, 14, 0, 4);
        return t;
    }

    private static Border Block(UIElement child) => new() { Child = child, Padding = new Thickness(14, 10, 14, 10), Margin = new Thickness(12, 3, 12, 3), CornerRadius = new CornerRadius(14), Background = Kit.Glass2 };

    /// <summary>A row to press, floating on its own: a small symbol, a name, one quiet line, and what else can be done at its right.</summary>
    private static FrameworkElement Row(string glyph, string title, string detail, Action click, UIElement? right = null)
    {
        var g = new Grid { ColumnSpacing = 10, MinHeight = 30 };
        g.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        g.ColumnDefinitions.Add(new ColumnDefinition());
        g.Children.Add(Kit.Icon(glyph, 14, Family));
        var names = new StackPanel { VerticalAlignment = VerticalAlignment.Center };
        names.Children.Add(Kit.T(title, 13.5, Kit.Semi));
        if (detail.Length > 0) names.Children.Add(Kit.T(detail, 12, null, Kit.Muted));
        SetColumn(names, 1);
        g.Children.Add(names);
        var b = new Button
        {
            Content = g, Padding = new Thickness(14, 7, 12, 7), CornerRadius = new CornerRadius(14), Background = Kit.Glass2, BorderThickness = new Thickness(0),
            HorizontalAlignment = HorizontalAlignment.Stretch, HorizontalContentAlignment = HorizontalAlignment.Stretch,
        };
        Microsoft.UI.Xaml.Automation.AutomationProperties.SetName(b, detail.Length > 0 ? $"{title}, {detail}" : title);
        b.Click += (_, _) => click();
        var holder = new Grid { Margin = new Thickness(12, 3, 12, 3) };
        holder.ColumnDefinitions.Add(new ColumnDefinition());
        holder.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        holder.Children.Add(b);
        if (right is FrameworkElement r) { r.VerticalAlignment = VerticalAlignment.Center; r.Margin = new Thickness(4, 0, 0, 0); SetColumn(r, 1); holder.Children.Add(r); }
        return holder;
    }

    // ---- changing the tree ----

    /// <summary>A change to the tree: done, then the map redrawn where it stands, with a way to take it back.</summary>
    private async Task Change(string method, object args)
    {
        await Ask(method, args);
        _undo.Visibility = Visibility.Visible;
        await Load();
        _ = W.Recount();
    }

    /// <summary>A button that keeps its own colour under the pointer and when pressed.</summary>
    private static void Fill(Button b, Brush brush)
    {
        b.Background = brush;
        foreach (var k in new[] { "ButtonBackground", "ButtonBackgroundPointerOver", "ButtonBackgroundPressed" }) b.Resources[k] = brush;
    }

    private (double X, double Y)? GroundAt(string tree)
    {
        var g = (_map["grounds"] as JsonArray)?.OfType<JsonObject>().FirstOrDefault(x => (x["tree"]?.GetValue<string>() ?? "") == tree);
        return g == null ? null : (g["x"]!.GetValue<double>(), g["y"]!.GetValue<double>());
    }

    /// <summary>A tree dropped somewhere else on the map: it stands there from now on, and the others stay under the eye where they were.</summary>
    private async Task PlaceTree(string tree, double dx, double dy)
    {
        var still = (_map["grounds"] as JsonArray)?.OfType<JsonObject>().Select(x => x["tree"]?.GetValue<string>() ?? "").FirstOrDefault(t => t != tree);
        var was = still == null ? null : GroundAt(still);
        try { await Ask("treePlace", new { tree, dx, dy }); }
        catch (EngineException e) { W.Say(e.Message); }
        await Load();
        var now = still == null ? null : GroundAt(still);
        if (was is { } a && now is { } b)
        {
            _move.TranslateX += (a.X - b.X) * _move.ScaleX;
            _move.TranslateY += (a.Y - b.Y) * _move.ScaleY;
            Mini();
        }
    }

    /// <summary>Every tree packed to the shape of the window, then all of it shown.</summary>
    private async Task Tidy()
    {
        try { await Ask("treeTidy", new { across = _host.ActualWidth / Math.Max(1, _host.ActualHeight) }); }
        catch (EngineException e) { W.Say(e.Message); return; }
        await Load();
        Fit();
    }

    /// <summary>A tree, from its tab on the map: its name and colour, and merging it into another.</summary>
    private void TreeSheet(JsonObject label, List<(string Tree, string Name)> others) => W.Sheet(close =>
    {
        var tree = label["tree"]?.GetValue<string>() ?? "";
        var typed = label["typed"]?.GetValue<string>() ?? "";
        var picked = label["tint"]?.GetValue<string>() ?? "";
        var s = new StackPanel { Padding = new Thickness(22), Spacing = 12 };
        s.Children.Add(Sheets.Head(label["name"]?.GetValue<string>() ?? "", "family", Kit.G.Tree, close));
        var error = Sheets.Error();

        // Its name: the app's own shows while nothing is typed, and comes back when the box is emptied.
        var box = Sheets.Box(label["auto"]?.GetValue<string>() ?? "", typed);
        box.MaxLength = 40;
        async Task Keep()
        {
            var name = box.Text.Trim();
            if (name == typed) return;
            try { await Ask("treeLook", new { tree, name }); typed = name; await Load(); }
            catch (EngineException e) { Sheets.Say(error, e.Message); }
        }
        box.LostFocus += (_, _) => _ = Keep();
        box.KeyDown += async (_, e) => { if (e.Key == Windows.System.VirtualKey.Enter) { e.Handled = true; await Keep(); close(); } };
        s.Children.Add(Sheets.Field("Name", box));

        var swatches = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 6 };
        void Mark()
        {
            foreach (var b in swatches.Children.OfType<Button>()) b.Content = (string)b.Tag == picked ? Kit.Icon(Kit.G.Check, 11, Kit.B("#FFFFFF")) : null;
        }
        foreach (var c in (_map["palette"] as JsonArray)?.OfType<JsonObject>() ?? [])
        {
            var tint = c["tint"]?.GetValue<string>() ?? "";
            var b = new Button { Width = 27, Height = 27, Padding = new Thickness(0), CornerRadius = new CornerRadius(8), BorderThickness = new Thickness(0), Tag = tint };
            Fill(b, Kit.B(c["colour"]?.GetValue<string>() ?? "#B45309"));
            Microsoft.UI.Xaml.Automation.AutomationProperties.SetName(b, "Colour " + (swatches.Children.Count + 1));
            b.Click += async (_, _) =>
            {
                try { await Ask("treeLook", new { tree, tint }); picked = tint; Mark(); await Load(); }
                catch (EngineException e) { Sheets.Say(error, e.Message); }
            };
            swatches.Children.Add(b);
        }
        Mark();
        s.Children.Add(Sheets.Field("Colour", swatches));

        // A tree beside yours can be made one with another.
        if (tree.Length > 0) foreach (var (other, otherName) in others)
        {
            Button? go = null;
            go = Kit.Btn("Merge into " + otherName, Kit.G.Tree, false, async () =>
            {
                go!.IsEnabled = false;
                try { await Change("treeMerge", new { tree, into = other }); close(); }
                catch (EngineException e) { Sheets.Say(error, e.Message); go.IsEnabled = true; }
            });
            go.HorizontalAlignment = HorizontalAlignment.Stretch;
            go.HorizontalContentAlignment = HorizontalAlignment.Left;
            go.Height = 40;
            s.Children.Add(go);
        }
        s.Children.Add(error);
        s.Children.Add(Sheets.Foot(Kit.Btn("Done", null, true, async () => { await Keep(); close(); })));
        return s;
    }, 440);

    private async Task Undo()
    {
        try
        {
            await Ask("familyUndo");
            _undo.Visibility = Visibility.Collapsed;
            await Load();
            _ = W.Recount();
        }
        catch (EngineException e) { W.Say(e.Message); }
    }

    /// <summary>A few choices side by side, one of them chosen.</summary>
    private static (StackPanel Row, Func<string> Chosen) Pick((string Value, string Label)[] options, string chosen)
    {
        var row = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 6 };
        var value = chosen;
        void Paint()
        {
            foreach (var b in row.Children.OfType<Button>())
            {
                var on = (string)b.Tag == value;
                b.Background = on ? new SolidColorBrush(Kit.Accent) : Kit.Glass2;
                ((TextBlock)b.Content).Foreground = on ? Kit.OnAccent : Kit.Ink;
            }
        }
        foreach (var (v, l) in options)
        {
            var b = new Button { Content = Kit.T(l, 12.5, Kit.Bold), Tag = v, Height = 34, Padding = new Thickness(14, 0, 14, 0), CornerRadius = new CornerRadius(10), BorderThickness = new Thickness(0) };
            Microsoft.UI.Xaml.Automation.AutomationProperties.SetName(b, l);
            // Pressing the chosen one again clears it, where nothing chosen is an answer too.
            b.Click += (_, _) => { value = value == v && options.All(o => o.Value.Length > 0) ? "" : v; Paint(); };
            row.Children.Add(b);
        }
        Paint();
        return (row, () => value);
    }

    private static readonly (string, string)[] Genders = [("m", "Male"), ("f", "Female"), ("t", "Other")];

    /// <summary>Someone new beside [of], or the first of a tree. A husband or wife can be picked from the tree by name.</summary>
    private void Add(string how, JsonObject? of, bool alone) => W.Sheet(close =>
    {
        var baseId = of?["id"]?.GetValue<string>() ?? "";
        var baseName = of?["shown"]?.GetValue<string>() ?? "";
        var title = how switch { "PARENT" => "Parent", "SPOUSE" => "Husband or wife", "CHILD" => "Child", "SIBLING" => "Brother or sister", _ => alone ? "New tree" : "Yourself" };
        var s = new StackPanel { Padding = new Thickness(22), Spacing = 10 };
        s.Children.Add(Sheets.Head(title, "family", Kit.G.Tree, close, baseName.Length > 0 ? "of " + baseName : null));

        var name = Sheets.Box();
        s.Children.Add(Sheets.Field("Name", name));
        // People already in the tree with that name, to marry instead of adding someone twice.
        var found = new StackPanel { Spacing = 4 };
        s.Children.Add(found);
        string existing = "", existingName = "", close2 = "";
        var baseGender = of?["gender"]?.GetValue<string>() ?? "";
        var (genderRow, gender) = Pick(Genders, how == "SPOUSE" ? baseGender switch { "m" => "f", "f" => "m", _ => "" } : "");
        var genderField = Sheets.Field("Gender", genderRow);
        s.Children.Add(genderField);
        var born = Sheets.Box("14 Aug 1968");
        var bornField = Sheets.Field("Born", born);
        s.Children.Add(bornField);
        var (shareRow, share) = Sheets.Toggle("Their children are both's", true);
        shareRow.Visibility = Visibility.Collapsed;
        s.Children.Add(shareRow);

        ComboBox? other = null;
        var spouses = (of?["spouses"] as JsonArray)?.OfType<JsonObject>().ToList() ?? [];
        if (how == "CHILD" && spouses.Count > 0)
        {
            other = Sheets.Choice(spouses.Select(x => (x["id"]!.GetValue<string>(), x["name"]?.GetValue<string>() ?? "")).Append(("", "Not known")), spouses[0]["id"]!.GetValue<string>());
            s.Children.Add(Sheets.Field("Other parent", other));
        }

        void Chose(string id, string shown, string kin)
        {
            existing = id; existingName = shown; close2 = kin;
            var picked = id.Length > 0;
            genderField.Visibility = bornField.Visibility = picked ? Visibility.Collapsed : Visibility.Visible;
            shareRow.Visibility = picked ? Visibility.Visible : Visibility.Collapsed;
            found.Children.Clear();
            if (!picked) return;
            name.Text = shown;
            var chip = new Grid { ColumnSpacing = 8 };
            chip.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
            chip.ColumnDefinitions.Add(new ColumnDefinition());
            chip.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
            chip.Children.Add(Kit.Icon(Kit.G.Check, 13, Family));
            var words = Kit.T(kin.Length > 0 ? $"Already in the tree · {baseName}'s {kin}" : "Already in the tree", 12.5, Kit.Semi, kin.Length > 0 ? new SolidColorBrush(Kit.Tint("danger")) : Kit.Ink);
            SetColumn(words, 1);
            chip.Children.Add(words);
            var x = Kit.IconBtn(Kit.G.Close, "Someone new instead", () => { Chose("", "", ""); name.Text = ""; name.Focus(FocusState.Programmatic); }, 26);
            SetColumn(x, 2);
            chip.Children.Add(x);
            found.Children.Add(new Border { Child = chip, Padding = new Thickness(12, 4, 4, 4), CornerRadius = new CornerRadius(12), Background = Kit.Glass2 });
        }

        if (how == "SPOUSE")
        {
            var wait = new DispatcherTimer { Interval = TimeSpan.FromMilliseconds(200) };
            wait.Tick += async (_, _) =>
            {
                wait.Stop();
                if (existing.Length > 0) return;
                var q = name.Text.Trim();
                JsonArray hits;
                try { hits = q.Length == 0 ? [] : await Ask("personFind", new { q, of = baseId }) as JsonArray ?? []; }
                catch (EngineException) { return; }
                if (existing.Length > 0 || name.Text.Trim() != q) return;
                found.Children.Clear();
                foreach (var h in hits.OfType<JsonObject>().Take(5))
                {
                    var hid = h["id"]!.GetValue<string>();
                    var hname = h["name"]?.GetValue<string>() ?? "";
                    var kin = h["close"]?.GetValue<string>() ?? "";
                    var detail = string.Join(" · ", new[] { h["rel"]?.GetValue<string>() ?? "", kin.Length > 0 ? $"{baseName}'s {kin}" : "" }.Where(v => v.Length > 0));
                    var row = Row(Kit.G.Person, hname, detail, () => Chose(hid, hname, kin));
                    row.Margin = new Thickness(0);
                    found.Children.Add(row);
                }
            };
            name.TextChanged += (_, _) =>
            {
                // Typing over a picked name lets go of the pick.
                if (existing.Length > 0 && name.Text != existingName) Chose("", "", "");
                wait.Stop(); wait.Start();
            };
        }

        var error = Sheets.Error();
        s.Children.Add(error);
        Button? go = null;
        async Task Send()
        {
            if (existing.Length > 0) await Change("personAdd", new { how, @base = baseId, existing, shareKids = share.IsOn });
            else await Change("personAdd", new { how, @base = baseId, name = name.Text, gender = gender(), born = born.Text, otherParent = other == null ? "" : Sheets.Chosen(other), alone });
        }
        async void Go()
        {
            Sheets.Say(error, "");
            // Close family can marry, once it's said out loud who they are to each other.
            if (existing.Length > 0 && close2.Length > 0)
            {
                Sheets.Confirm(W, $"{existingName} is {baseName}'s {close2}", "Marry them all the same?", "Marry", Send, danger: false, kind: "keys");
                return;
            }
            go!.IsEnabled = false;
            try { await Send(); close(); }
            catch (EngineException e) { Sheets.Say(error, e.Message); go.IsEnabled = true; }
        }
        go = Kit.Btn("Add", null, true, Go);
        name.KeyDown += (_, e) => { if (e.Key == Windows.System.VirtualKey.Enter) Go(); };
        born.KeyDown += (_, e) => { if (e.Key == Windows.System.VirtualKey.Enter) Go(); };
        s.Children.Add(Sheets.Foot(Kit.Btn("Cancel", null, false, close), go));
        s.Loaded += (_, _) => name.Focus(FocusState.Programmatic);
        return new ScrollViewer { Content = s, VerticalScrollBarVisibility = ScrollBarVisibility.Auto };
    }, 440);

    private void Edit(JsonObject p) => W.Sheet(close =>
    {
        var id = p["id"]!.GetValue<string>();
        var s = new StackPanel { Padding = new Thickness(22), Spacing = 10 };
        s.Children.Add(Sheets.Head(p["shown"]?.GetValue<string>() ?? "", "family", Kit.G.Edit, close));
        var name = Sheets.Box("", p["name"]?.GetValue<string>() ?? "");
        s.Children.Add(Sheets.Field("Name", name));
        var (genderRow, gender) = Pick(Genders, p["gender"]?.GetValue<string>() ?? "");
        s.Children.Add(Sheets.Field("Gender", genderRow));
        var born = Sheets.Box("14 Aug 1968, Aug 1968 or 1968", p["born"]?.GetValue<string>() ?? "");
        s.Children.Add(Sheets.Field("Born", born));
        var (aboutRow, about) = Sheets.Toggle("The year is a guess", p["bornAbout"]?.GetValue<bool>() == true);
        s.Children.Add(aboutRow);
        var (diedRow, died) = Sheets.Toggle("Passed away", p["died"]?.GetValue<bool>() == true);
        s.Children.Add(diedRow);
        var diedOn = Sheets.Box("3 Mar 2011 or 2011", p["diedOn"]?.GetValue<string>() ?? "");
        var diedField = Sheets.Field("When", diedOn);
        diedField.Visibility = died.IsOn ? Visibility.Visible : Visibility.Collapsed;
        died.Toggled += (_, _) => diedField.Visibility = died.IsOn ? Visibility.Visible : Visibility.Collapsed;
        s.Children.Add(diedField);
        var notes = new TextBox { Text = (p["notes"]?.GetValue<string>() ?? "").Replace("\n", "\r"), AcceptsReturn = true, TextWrapping = TextWrapping.Wrap, MinHeight = 70, MaxHeight = 160, CornerRadius = new CornerRadius(10), FontFamily = Kit.Font, FontSize = 13.5 };
        s.Children.Add(Sheets.Field("Notes", notes));
        var wasMe = p["me"]?.GetValue<bool>() == true;
        var (meRow, me) = Sheets.Toggle("This is me", wasMe);
        if (!wasMe && p["kin"]?.GetValue<bool>() != false) s.Children.Add(meRow);
        var error = Sheets.Error();
        s.Children.Add(error);
        Button? go = null;
        go = Kit.Btn("Save", Kit.G.Check, true, async () =>
        {
            Sheets.Say(error, "");
            go!.IsEnabled = false;
            try
            {
                await Change("personSave", new
                {
                    id, name = name.Text, gender = gender(), born = born.Text, bornAbout = about.IsOn, died = died.IsOn, diedOn = diedOn.Text,
                    notes = notes.Text.Replace("\r\n", "\n").Replace('\r', '\n'), me = me.IsOn,
                });
                close();
            }
            catch (EngineException e) { Sheets.Say(error, e.Message); go.IsEnabled = true; }
        });
        s.Children.Add(Sheets.Foot(Kit.Btn("Cancel", null, false, close), go));
        return new ScrollViewer { Content = s, VerticalScrollBarVisibility = ScrollBarVisibility.Auto };
    }, 440);

    /// <summary>Married, living apart or divorced, and the years when known.</summary>
    private void Marriage(JsonObject p, JsonObject spouse) => W.Sheet(close =>
    {
        var a = p["id"]!.GetValue<string>();
        var b = spouse["id"]!.GetValue<string>();
        var s = new StackPanel { Padding = new Thickness(22), Spacing = 10 };
        s.Children.Add(Sheets.Head($"{p["shown"]?.GetValue<string>()} and {spouse["name"]?.GetValue<string>()}", "family", Kit.G.Heart, close));
        var (stateRow, state) = Pick([("", "Married"), ("sep", "Living apart"), ("div", "Divorced")], spouse["state"]?.GetValue<string>() ?? "");
        s.Children.Add(stateRow);
        var years = Regex.Matches(spouse["years"]?.GetValue<string>() ?? "", @"\d{4}").Select(m => m.Value).ToList();
        var since = Sheets.Box("1994", years.ElementAtOrDefault(0) ?? "");
        var until = Sheets.Box("2010", years.ElementAtOrDefault(1) ?? "");
        var g = new Grid { ColumnSpacing = 10 };
        g.ColumnDefinitions.Add(new ColumnDefinition());
        g.ColumnDefinitions.Add(new ColumnDefinition());
        g.Children.Add(Sheets.Field("Married in", since));
        var untilField = Sheets.Field("Until", until);
        SetColumn(untilField, 1);
        g.Children.Add(untilField);
        s.Children.Add(g);
        var error = Sheets.Error();
        s.Children.Add(error);
        Button? go = null;
        go = Kit.Btn("Save", Kit.G.Check, true, async () =>
        {
            Sheets.Say(error, "");
            go!.IsEnabled = false;
            try { await Change("personMarriage", new { a, b, state = state(), since = since.Text.Trim(), until = until.Text.Trim() }); close(); }
            catch (EngineException e) { Sheets.Say(error, e.Message); go.IsEnabled = true; }
        });
        s.Children.Add(Sheets.Foot(Kit.Btn("Cancel", null, false, close), go));
        return s;
    }, 440);
}
