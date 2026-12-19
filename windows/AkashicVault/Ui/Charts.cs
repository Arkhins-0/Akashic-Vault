using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;
using Microsoft.UI.Xaml.Shapes;
using Windows.Foundation;
using Windows.UI;
using Path = Microsoft.UI.Xaml.Shapes.Path;
using Colors = Microsoft.UI.Colors;

namespace Akashic.Ui;

/// <summary>
/// A chart over time in one tint: a 2 px line with a soft fill. A dashed line marks a limit once
/// the values come near it. The pointer reads a point; the figure on top shows it with its day.
/// </summary>
public sealed class LineChart : Grid
{
    private readonly List<(long At, double Value)> _points;
    private readonly Func<double, string> _format;
    private readonly double? _limit;
    private readonly Color _color;
    private readonly Canvas _canvas = new() { Height = 130 };
    private readonly TextBlock _figure;
    private readonly TextBlock _day;
    private readonly string _total;

    public LineChart(string title, Color color, List<(long At, double Value)> points, Func<double, string> format, double? limit = null, string? total = null)
    {
        _points = points; _format = format; _limit = limit; _color = color;
        _total = total ?? (points.Count > 0 ? format(points[^1].Value) : "");
        RowDefinitions.Add(new RowDefinition { Height = GridLength.Auto });
        RowDefinitions.Add(new RowDefinition { Height = GridLength.Auto });
        RowDefinitions.Add(new RowDefinition { Height = GridLength.Auto });
        RowDefinitions.Add(new RowDefinition { Height = GridLength.Auto });

        var head = new Grid();
        head.ColumnDefinitions.Add(new ColumnDefinition());
        head.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        head.Children.Add(Kit.T(title, 12, Kit.Bold, Kit.Muted));
        _day = Kit.T("", 11.5, null, Kit.Muted);
        SetColumn(_day, 1);
        head.Children.Add(_day);
        Children.Add(head);

        _figure = Kit.T(_total, 22, Kit.Heavy);
        _figure.Margin = new Thickness(0, 2, 0, 8);
        SetRow(_figure, 1);
        Children.Add(_figure);

        _canvas.Background = new SolidColorBrush(Colors.Transparent);
        SetRow(_canvas, 2);
        Children.Add(_canvas);

        var foot = new Grid { Margin = new Thickness(0, 6, 0, 0) };
        if (points.Count > 0)
        {
            foot.Children.Add(Kit.T(Day(points[0].At), 10.5, null, Kit.Muted));
            var last = Kit.T(Day(points[^1].At), 10.5, null, Kit.Muted);
            last.HorizontalAlignment = HorizontalAlignment.Right;
            foot.Children.Add(last);
        }
        SetRow(foot, 3);
        Children.Add(foot);

        _canvas.SizeChanged += (_, _) => Draw(null);
        _canvas.PointerMoved += (_, e) => Draw(Nearest(e.GetCurrentPoint(_canvas).Position.X));
        _canvas.PointerPressed += (_, e) => Draw(Nearest(e.GetCurrentPoint(_canvas).Position.X));
        _canvas.PointerExited += (_, _) => Draw(null);
    }

    private static string Day(long ms) => DateTimeOffset.FromUnixTimeMilliseconds(ms).ToString("d MMM");

    private double Top
    {
        get
        {
            var most = _points.Count == 0 ? 0 : _points.Max(p => p.Value);
            // A far-off limit would flatten the line: it only sets the scale once the values are halfway there.
            var with = _limit is { } l && most >= l * 0.5 ? Math.Max(most, l) : most;
            return with <= 0 ? 1.25 : with * 1.25;
        }
    }

    private double X(int i, double w)
    {
        var from = _points[0].At; var to = _points[^1].At;
        return to == from ? w / 2 : 4 + (w - 8) * (_points[i].At - from) / (double)(to - from);
    }

    private int? Nearest(double x)
    {
        if (_points.Count == 0) return null;
        var w = _canvas.ActualWidth;
        var best = 0; var gap = double.MaxValue;
        for (var i = 0; i < _points.Count; i++) { var d = Math.Abs(X(i, w) - x); if (d < gap) { gap = d; best = i; } }
        return best;
    }

    private void Draw(int? picked)
    {
        _canvas.Children.Clear();
        var w = _canvas.ActualWidth; var h = _canvas.ActualHeight;
        if (w <= 0 || h <= 0 || _points.Count == 0) return;
        var top = Top;
        double Y(double v) => h - v / top * h;
        // A quiet grid: the floor, half way, and the top of the scale with its amount.
        foreach (var f in new[] { 0.0, 0.5, 1.0 })
        {
            var y = Y(top / 1.25 * f);
            _canvas.Children.Add(new Line { X1 = 0, X2 = w, Y1 = y, Y2 = y, Stroke = Kit.Line, StrokeThickness = 1 });
        }
        var label = Kit.T(_format(top / 1.25), 10.5, null, Kit.Muted);
        Canvas.SetTop(label, Y(top / 1.25) - 17);
        _canvas.Children.Add(label);
        if (_limit is { } lim && lim <= top)
        {
            var y = Y(lim);
            _canvas.Children.Add(new Line { X1 = 0, X2 = w, Y1 = y, Y2 = y, Stroke = new SolidColorBrush(Kit.Tint("danger")), StrokeThickness = 1.5, StrokeDashArray = [4, 3], Opacity = 0.75 });
        }
        var pts = _points.Select((p, i) => new Point(X(i, w), Y(p.Value))).ToList();
        if (pts.Count > 1)
        {
            var line = new PathFigure { StartPoint = pts[0] };
            foreach (var p in pts.Skip(1)) line.Segments.Add(new LineSegment { Point = p });
            var area = new PathFigure { StartPoint = new Point(pts[0].X, h), IsClosed = true };
            foreach (var p in pts) area.Segments.Add(new LineSegment { Point = p });
            area.Segments.Add(new LineSegment { Point = new Point(pts[^1].X, h) });
            var fill = new LinearGradientBrush { StartPoint = new Point(0, 0), EndPoint = new Point(0, 1) };
            fill.GradientStops.Add(new GradientStop { Color = Color.FromArgb(60, _color.R, _color.G, _color.B), Offset = 0 });
            fill.GradientStops.Add(new GradientStop { Color = Color.FromArgb(0, _color.R, _color.G, _color.B), Offset = 1 });
            _canvas.Children.Add(new Path { Data = new PathGeometry { Figures = { area } }, Fill = fill });
            _canvas.Children.Add(new Path { Data = new PathGeometry { Figures = { line } }, Stroke = new SolidColorBrush(_color), StrokeThickness = 2, StrokeLineJoin = PenLineJoin.Round, StrokeStartLineCap = PenLineCap.Round, StrokeEndLineCap = PenLineCap.Round });
        }
        var at = picked ?? pts.Count - 1;
        if (picked is { } i)
        {
            _canvas.Children.Add(new Line { X1 = pts[i].X, X2 = pts[i].X, Y1 = 0, Y2 = h, Stroke = Kit.Muted, StrokeThickness = 1, Opacity = 0.5 });
            _figure.Text = _format(_points[i].Value);
            _day.Text = Day(_points[i].At);
        }
        else { _figure.Text = _total; _day.Text = ""; }
        var dot = new Ellipse { Width = 9, Height = 9, Fill = new SolidColorBrush(_color), Stroke = Kit.Glass, StrokeThickness = 2 };
        Canvas.SetLeft(dot, pts[at].X - 4.5); Canvas.SetTop(dot, pts[at].Y - 4.5);
        _canvas.Children.Add(dot);
    }
}

/// <summary>Amounts side by side, one bar a row, each against its limit when there is one, else against the biggest.</summary>
public sealed class BarList : StackPanel
{
    public BarList(string title, Color color, IEnumerable<(string Name, double Value, string Text, double? Limit)> bars)
    {
        Spacing = 10;
        Children.Add(Kit.T(title, 12, Kit.Bold, Kit.Muted));
        var list = bars.ToList();
        var most = list.Count == 0 ? 1 : Math.Max(1e-9, list.Max(b => b.Value));
        foreach (var b in list)
        {
            var row = new Grid();
            row.ColumnDefinitions.Add(new ColumnDefinition());
            row.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
            row.Children.Add(Kit.T(b.Name, 12.5, Kit.Semi));
            var t = Kit.T(b.Text, 12, null, Kit.Muted);
            Grid.SetColumn(t, 1);
            row.Children.Add(t);
            var box = new StackPanel { Spacing = 5 };
            box.Children.Add(row);
            // A meter that fills its width: its fill is a share of whatever width it gets.
            var share = Math.Clamp(b.Value / (b.Limit ?? most), 0, 1);
            var track = new Grid { Height = 8 };
            track.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(Math.Max(share, 0.005), GridUnitType.Star) });
            track.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(Math.Max(1 - share, 0.0001), GridUnitType.Star) });
            var bg = new Border { CornerRadius = new CornerRadius(4), Background = Kit.Hover };
            Grid.SetColumnSpan(bg, 2);
            track.Children.Add(bg);
            var fillColor = b.Limit is { } l && b.Value >= l ? Kit.Tint("danger") : b.Limit is { } l2 && b.Value >= l2 * 0.8 ? Kit.Tint("keys") : color;
            track.Children.Add(new Border { CornerRadius = new CornerRadius(4), Background = new SolidColorBrush(fillColor) });
            box.Children.Add(track);
            Children.Add(box);
        }
    }
}
