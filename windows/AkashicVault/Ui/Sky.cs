using Microsoft.UI;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;
using Microsoft.UI.Xaml.Shapes;
using Windows.Foundation;
using Windows.UI;
using Path = Microsoft.UI.Xaml.Shapes.Path;

namespace Akashic.Ui;

/// <summary>
/// The living sky behind every page, ported from the phone (shared/.../ui/Sky.kt): its colours follow
/// the hour, with hills and pines at the foot, the sun or moon rising from them, stars that twinkle by
/// night and birds by day. Text and glass flip between light and dark with it (<see cref="DarkText"/>).
/// </summary>
public static class Sky
{
    private record Key(double Hour, uint[] Colors, double Night);

    private static readonly uint[] NightKey = [0xFF0A1430, 0xFF1B2A5C, 0xFF3E5390, 0xFF34487F, 0xFF0C142D, 0xFF070C1E];
    private static readonly Key[] Keys =
    [
        new(0, NightKey, 1),
        new(4.6, NightKey, 1),
        new(5.6, [0xFF2A2C66, 0xFF6B5394, 0xFFD08AA2, 0xFF6A5A92, 0xFF241C46, 0xFF170F2E], 0.6),
        new(6.6, [0xFF7B6CD9, 0xFFE99AB8, 0xFFFFC9A0, 0xFFE6AFC5, 0xFF5D4A86, 0xFF3E2E66], 0.1),
        new(8.5, [0xFF8B7BE0, 0xFFE7A6C6, 0xFFFFD9BD, 0xFFEDB8CB, 0xFF5D4A86, 0xFF3E2E66], 0),
        new(13, [0xFF9A8EEA, 0xFFEDB6D0, 0xFFFFE4CF, 0xFFF0C2D2, 0xFF64508E, 0xFF43336D], 0),
        new(16.4, [0xFF8B7BE0, 0xFFE7A6C6, 0xFFFFD9BD, 0xFFEDB8CB, 0xFF5D4A86, 0xFF3E2E66], 0),
        new(17.9, [0xFF7563D2, 0xFFE58FB0, 0xFFFFC08F, 0xFFE9A6BF, 0xFF57437F, 0xFF392A60], 0.1),
        new(19.0, [0xFF2B2A6B, 0xFF6A4C93, 0xFFD08AA2, 0xFF5A4C86, 0xFF1F1A3E, 0xFF140F2A], 0.6),
        new(20.2, [0xFF0E1838, 0xFF1E2D5E, 0xFF3E5390, 0xFF34487F, 0xFF0C142D, 0xFF070C1E], 1),
        new(24, NightKey, 1),
    ];

    /// <summary>The sky's colours at an hour: top, mid, low, far hills, near hills, trees, and how much night.</summary>
    public record Colors6(Color Top, Color Mid, Color Low, Color Far, Color Near, Color Tree, double Night);

    public static double HourNow() { var n = DateTime.Now; return n.Hour + n.Minute / 60.0 + n.Second / 3600.0; }

    public static Colors6 At(double hour)
    {
        var h = ((hour % 24) + 24) % 24;
        var i = 0;
        while (i < Keys.Length - 2 && h >= Keys[i + 1].Hour) i++;
        var a = Keys[i]; var b = Keys[i + 1];
        var t = Math.Clamp((h - a.Hour) / (b.Hour - a.Hour), 0, 1);
        Color M(int k) => Lerp(Argb(a.Colors[k]), Argb(b.Colors[k]), t);
        return new Colors6(M(0), M(1), M(2), M(3), M(4), M(5), a.Night + (b.Night - a.Night) * t);
    }

    /// <summary>True when light text reads better on the sky at this hour (as the phone's sky tone).</summary>
    public static bool DarkText(double hour)
    {
        var k = At(hour);
        var c = Lerp(k.Top, k.Mid, 0.5);
        var x = Math.Clamp((Luminance(c) - 0.17) / 0.07, 0, 1);
        return x * x * (3 - 2 * x) < 0.5;
    }

    public static Color Argb(uint v) => Color.FromArgb((byte)(v >> 24), (byte)(v >> 16), (byte)(v >> 8), (byte)v);

    public static Color Lerp(Color a, Color b, double t) => Color.FromArgb(
        (byte)(a.A + (b.A - a.A) * t), (byte)(a.R + (b.R - a.R) * t), (byte)(a.G + (b.G - a.G) * t), (byte)(a.B + (b.B - a.B) * t));

    public static Color Alpha(Color c, double a) => Color.FromArgb((byte)Math.Clamp(a * 255, 0, 255), c.R, c.G, c.B);

    private static double Luminance(Color c)
    {
        static double L(byte v) { var s = v / 255.0; return s <= 0.03928 ? s / 12.92 : Math.Pow((s + 0.055) / 1.055, 2.4); }
        return 0.2126 * L(c.R) + 0.7152 * L(c.G) + 0.0722 * L(c.B);
    }
}

/// <summary>The sky drawn into a canvas that fills the window and stays put under the pages.</summary>
public sealed class SkyView : Canvas
{
    private sealed record Star(double X, double Y, double R, double Tw, double A, Ellipse Dot);
    private sealed class Bird { public double X, Y, S, V, F; public Path Line = new(); }

    private readonly Random _rnd = new(11);
    private readonly List<Star> _stars = [];
    private readonly List<Bird> _birds = [];
    private readonly Rectangle _fill = new();
    private readonly Canvas _still = new();
    private readonly Canvas _starLayer = new();
    private readonly Canvas _birdLayer = new();
    private readonly DispatcherTimer _frame = new() { Interval = TimeSpan.FromMilliseconds(80) };
    private int _drawnMinute = -1;
    private Size _drawnFor;
    private DateTime _last = DateTime.Now;
    private double _hour = Sky.HourNow();

    /// <summary>Set to hold the sky at a fixed hour (minutes after midnight), as the phone's setting.</summary>
    public int? FixedMinute { get; set; }

    public SkyView()
    {
        IsHitTestVisible = false;
        Children.Add(_fill);
        Children.Add(_starLayer);
        Children.Add(_still);
        Children.Add(_birdLayer);
        for (var i = 0; i < 70; i++)
        {
            var dot = new Ellipse { Fill = new SolidColorBrush(Colors.White) };
            _stars.Add(new Star(_rnd.NextDouble(), _rnd.NextDouble() * 0.7, 0.5 + _rnd.NextDouble() * 0.9, _rnd.NextDouble() * 6.28, 0.3 + _rnd.NextDouble() * 0.6, dot));
            _starLayer.Children.Add(dot);
        }
        for (var i = 0; i < 5; i++)
        {
            var b = new Bird { X = _rnd.NextDouble(), Y = 70 + _rnd.NextDouble() * 130, S = 3 + _rnd.NextDouble() * 2, V = 0.12 + _rnd.NextDouble() * 0.14, F = _rnd.NextDouble() * 6.28 };
            b.Line.StrokeThickness = 1.4;
            _birds.Add(b);
            _birdLayer.Children.Add(b.Line);
        }
        SizeChanged += (_, _) => Draw(force: true);
        Loaded += (_, _) => { Draw(force: true); _frame.Start(); };
        Unloaded += (_, _) => _frame.Stop();
        _frame.Tick += (_, _) => Draw(force: false);
    }

    public double Hour => _hour;

    // Sizes follow a 300-wide phone scaled to the window's height, and the scene spreads across its width.
    private double Sx => ActualWidth / 300;
    private double S => Math.Min(ActualWidth / 300, ActualHeight / 650);

    private void Draw(bool force)
    {
        var w = ActualWidth; var h = ActualHeight;
        if (w < 1 || h < 1) return;
        _hour = FixedMinute is int m ? m / 60.0 : Sky.HourNow();
        var k = Sky.At(_hour);
        var minute = (int)(_hour * 60);
        if (force || minute != _drawnMinute || _drawnFor != new Size(w, h))
        {
            _drawnMinute = minute; _drawnFor = new Size(w, h);
            _fill.Width = w; _fill.Height = h;
            var g = new LinearGradientBrush { StartPoint = new Point(0.5, 0), EndPoint = new Point(0.5, 0.85) };
            g.GradientStops.Add(new GradientStop { Color = k.Top, Offset = 0 });
            g.GradientStops.Add(new GradientStop { Color = k.Mid, Offset = 0.55 });
            g.GradientStops.Add(new GradientStop { Color = k.Low, Offset = 1 });
            _fill.Fill = g;
            DrawStill(k, w, h);
        }
        var dt = Math.Clamp((DateTime.Now - _last).TotalMilliseconds, 0, 200) / 16.7;
        _last = DateTime.Now;
        // Stars by night, twinkling.
        var tf = Environment.TickCount64 / 16.7;
        _starLayer.Visibility = k.Night > 0.05 ? Visibility.Visible : Visibility.Collapsed;
        if (k.Night > 0.05)
            foreach (var q in _stars)
            {
                var r = q.R * S;
                q.Dot.Width = q.Dot.Height = r * 2;
                SetLeft(q.Dot, q.X * w - r); SetTop(q.Dot, q.Y * h - r);
                q.Dot.Opacity = Math.Clamp(q.A * (0.55 + 0.45 * Math.Sin(tf / 22 + q.Tw)) * k.Night, 0, 1);
            }
        // Birds by day.
        var birdA = Math.Clamp(((1 - k.Night) - 0.15) / 0.5, 0, 1);
        _birdLayer.Visibility = birdA > 0 ? Visibility.Visible : Visibility.Collapsed;
        if (birdA > 0)
            foreach (var b in _birds)
            {
                b.X -= b.V * dt / 300; b.F += 0.08 * dt;
                if (b.X < -0.04) b.X = 1.04;
                double x = b.X * w, y = b.Y * S, sz = b.S * S, wing = Math.Sin(b.F) * sz * 0.5;
                var fig = new PathFigure { StartPoint = new Point(x - sz, y - wing) };
                fig.Segments.Add(new QuadraticBezierSegment { Point1 = new Point(x - sz * 0.4, y - wing * 0.2), Point2 = new Point(x, y) });
                fig.Segments.Add(new QuadraticBezierSegment { Point1 = new Point(x + sz * 0.4, y - wing * 0.2), Point2 = new Point(x + sz, y - wing) });
                b.Line.Data = new PathGeometry { Figures = { fig } };
                b.Line.Stroke = new SolidColorBrush(Sky.Alpha(k.Near, birdA));
            }
    }

    /// <summary>The parts that move only with the hour: sun or moon, five ridges of hills and the pines on the near two.</summary>
    private void DrawStill(Sky.Colors6 k, double w, double h)
    {
        _still.Children.Clear();
        Bodies(w, h);
        double Squash(double y) => h - (h - y) * 0.5;
        List<Point> Layer(double b, double amp, double f, double ph, double tilt)
        {
            var pts = new List<Point>();
            for (var xd = -10.0; xd <= 310; xd += 4)
            {
                var y = b + tilt * S * (xd / 300) - amp * S * (0.62 * Math.Sin(xd * f + ph) + 0.38 * Math.Sin(xd * f * 2.3 + ph * 1.9));
                pts.Add(new Point(xd * Sx, Squash(y)));
            }
            return pts;
        }
        var ridges = new[]
        {
            Layer(h * .62, 26, .012, 1.1, -18), Layer(h * .68, 22, .016, 2.6, 10), Layer(h * .74, 18, .019, .4, -24),
            Layer(h * .81, 14, .022, 3.3, 20), Layer(h * .86, 9, .014, 1.9, 46),
        };
        var five = new[] { Sky.Lerp(k.Far, k.Low, .4), k.Far, Sky.Lerp(k.Far, k.Near, .35), Sky.Lerp(k.Far, k.Near, .68), k.Near };
        var treeFar = Sky.Lerp(k.Far, k.Tree, .7);
        var r = new Random(7);
        for (var i = 0; i < ridges.Length; i++)
        {
            var pts = ridges[i];
            var top = pts.Min(p => p.Y);
            var fig = new PathFigure { StartPoint = new Point(pts[0].X, h), IsClosed = true };
            foreach (var p in pts) fig.Segments.Add(new LineSegment { Point = p });
            fig.Segments.Add(new LineSegment { Point = new Point(pts[^1].X, h) });
            var fill = new LinearGradientBrush { StartPoint = new Point(0, top), EndPoint = new Point(0, top + 70 * S), MappingMode = BrushMappingMode.Absolute };
            fill.GradientStops.Add(new GradientStop { Color = five[i], Offset = 0 });
            fill.GradientStops.Add(new GradientStop { Color = Sky.Lerp(five[i], k.Low, .55 - i * .09), Offset = 1 });
            _still.Children.Add(new Path { Data = new PathGeometry { Figures = { fig } }, Fill = fill });
            if (i == 3) _still.Children.Add(Pines(pts, r, [(10, 120, 9, 16, 5, 9), (215, 290, 8, 14, 5, 10)], treeFar));
            if (i == 4) _still.Children.Add(Pines(pts, r, [(-4, 80, 24, 46, 7, 12), (180, 310, 20, 42, 7, 13)], k.Tree));
        }
    }

    private Path Pines(List<Point> ridge, Random r, (double From, double To, double HMin, double HMax, double GapA, double GapB)[] runs, Color color)
    {
        var geo = new PathGeometry();
        foreach (var run in runs)
            for (var xd = run.From; xd < run.To; xd += run.GapA + r.NextDouble() * (run.GapB - run.GapA))
            {
                var i = Math.Clamp((int)((xd + 10) / 4), 0, ridge.Count - 1);
                var th = (run.HMin + r.NextDouble() * (run.HMax - run.HMin)) * S;
                var tw = th * (0.2 + r.NextDouble() * 0.05);
                double x = xd * Sx, y = ridge[i].Y + 3 * S;
                for (var t = 0; t < 5; t++)
                {
                    var top = y - th + t * th * .16; var bottom = top + th * .3; var half = tw * (.35 + t * .16);
                    var f = new PathFigure { StartPoint = new Point(x, top), IsClosed = true };
                    f.Segments.Add(new QuadraticBezierSegment { Point1 = new Point(x + half * .4, bottom - th * .08), Point2 = new Point(x + half, bottom) });
                    f.Segments.Add(new LineSegment { Point = new Point(x - half, bottom) });
                    f.Segments.Add(new QuadraticBezierSegment { Point1 = new Point(x - half * .4, bottom - th * .08), Point2 = new Point(x, top) });
                    geo.Figures.Add(f);
                }
            }
        return new Path { Data = geo, Fill = new SolidColorBrush(color) };
    }

    /// <summary>Sun and moon rise from the hills and stay low, glowing through the cards.</summary>
    private void Bodies(double w, double h)
    {
        (double X, double Y, double T)? Arc(double from, double to)
        {
            var len = (to - from + 24) % 24;
            var t = ((_hour - from + 24) % 24) / len;
            if (t < 0 || t > 1) return null;
            return (w * (0.1 + 0.8 * t), h * 0.84 - Math.Sqrt(Math.Max(0, Math.Sin(Math.PI * t))) * h * 0.5, t);
        }
        void Disc(double x, double y, double radius, Brush fill)
        {
            var e = new Ellipse { Width = radius * 2, Height = radius * 2, Fill = fill };
            SetLeft(e, x - radius); SetTop(e, y - radius);
            _still.Children.Add(e);
        }
        RadialGradientBrush Glow(Color c, double a)
        {
            var g = new RadialGradientBrush();
            g.GradientStops.Add(new GradientStop { Color = Sky.Alpha(c, a), Offset = 0 });
            g.GradientStops.Add(new GradientStop { Color = Sky.Alpha(c, 0), Offset = 1 });
            return g;
        }
        if (_hour >= 18.4 || _hour <= 6.1)
        {
            if (Arc(18.4, 6.1) is { } moon)
            {
                Disc(moon.X, moon.Y, 70 * S, Glow(Sky.Argb(0xFFDCE4FF), 0.32));
                Disc(moon.X, moon.Y, 16 * S, new SolidColorBrush(Sky.Argb(0xFFEEF1FF)));
                foreach (var (dx, dy, cr) in new[] { (-5.0, -4.0, 3.2), (4.0, 2.5, 4.4), (-1.5, 6.5, 2.1), (5.5, -6.5, 1.8) })
                    Disc(moon.X + dx * S, moon.Y + dy * S, cr * S, new SolidColorBrush(Sky.Argb(0x73AAB4D7)));
            }
        }
        if (_hour >= 5.9 && _hour <= 18.6 && Arc(5.9, 18.6) is { } sun)
        {
            var low = 1 - Math.Sin(Math.PI * sun.T);
            var col = low > .5 ? Sky.Argb(0xFFFFD6AA) : Sky.Argb(0xFFFFF6DE);
            var glow = (100 + low * 50) * S;
            Disc(sun.X, sun.Y, glow, Glow(col, .5 + low * .2));
            Disc(sun.X, sun.Y, (26 + low * 6) * S, new SolidColorBrush(col));
        }
    }
}
