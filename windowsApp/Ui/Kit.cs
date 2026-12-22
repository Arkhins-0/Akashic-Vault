using Microsoft.UI;
using Microsoft.UI.Text;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;
using Windows.UI;
using FontWeight = Windows.UI.Text.FontWeight;

namespace Akashic.Ui;

/// <summary>
/// The Akashic look for Windows: one colour per kind, glass cards over the sky, Plus Jakarta Sans
/// where installed (Segoe UI Variable otherwise), and few words.
/// </summary>
public static class Kit
{
    /// <summary>Night sky: light text on dark glass. Set by the sky before anything is drawn.</summary>
    public static bool Dark { get; set; }

    // Plus Jakarta Sans from the app's own files (Assets/Fonts), one file a weight, as on Android.
    public static readonly FontFamily Font = new("ms-appx:///Assets/Fonts/jakarta.ttf#Plus Jakarta Sans, Segoe UI Variable Text, Segoe UI");
    public static readonly FontFamily FontSemi = new("ms-appx:///Assets/Fonts/jakarta_semi_bold.ttf#Plus Jakarta Sans SemiBold, Segoe UI Variable Text, Segoe UI");
    public static readonly FontFamily FontBold = new("ms-appx:///Assets/Fonts/jakarta_bold.ttf#Plus Jakarta Sans, Segoe UI Variable Text, Segoe UI");

    /// <summary>The Jakarta file for a weight: regular, semibold, or bold (bold and heavier).</summary>
    public static FontFamily FontFor(FontWeight w) => w.Weight >= 700 ? FontBold : w.Weight >= 600 ? FontSemi : Font;
    public static readonly FontFamily Mono = new("Cascadia Mono, Consolas");
    public static readonly FontFamily Icons = new("Segoe Fluent Icons, Segoe MDL2 Assets");

    public static Color C(string hex)
    {
        hex = hex.TrimStart('#');
        if (hex.Length == 6) hex = "FF" + hex;
        var v = Convert.ToUInt32(hex, 16);
        return Color.FromArgb((byte)(v >> 24), (byte)(v >> 16), (byte)(v >> 8), (byte)v);
    }

    public static SolidColorBrush B(string hex) => new(C(hex));
    public static SolidColorBrush B(Color c, double alpha = 1) => new(Color.FromArgb((byte)(c.A * alpha), c.R, c.G, c.B));

    // ---- colours of the theme ----
    // The phone's sky scheme (skyScheme in Sky.kt): text and glass over the sky, dark or light with it.
    public static SolidColorBrush Ink => B(Dark ? "#F2F3F8" : "#161A22");
    public static SolidColorBrush Muted => B(Dark ? "#C9CEDD" : "#454C5C");
    public static SolidColorBrush Faint => B(Dark ? "#9AA2B8" : "#6B7383");
    // The accent of the theme the user picked (Iris until the engine says otherwise), dark and light.
    public static string AccentDarkHex = "#FFA5B4FC", OnAccentDarkHex = "#FF1E1B4B", AccentLightHex = "#FF5154D9", OnAccentLightHex = "#FFFFFFFF";
    public static Color Accent => C(Dark ? AccentDarkHex : AccentLightHex);
    public static SolidColorBrush OnAccent => B(Dark ? OnAccentDarkHex : OnAccentLightHex);
    public static SolidColorBrush Glass => B(Dark ? "#8C141A30" : "#ADFFFFFF");
    public static SolidColorBrush Glass2 => B(Dark ? "#8C2A3160" : "#75FFFFFF");
    public static SolidColorBrush Line => B(Dark ? "#1FFFFFFF" : "#14161A22");
    public static SolidColorBrush Hover => B(Dark ? "#10EEF0F6" : "#0D161A22");
    public static SolidColorBrush Selected => B(Accent, Dark ? 0.18 : 0.13);

    /// <summary>One colour per kind, light and dark, as on Android.</summary>
    public static Color Tint(string kind) => C(kind switch
    {
        "codes" => Dark ? "#A5B4FC" : "#6366F1",
        "logins" or "contacts" => Dark ? "#7DD3FC" : "#0EA5E9",
        "recovery" => Dark ? "#5EEAD4" : "#14B8A6",
        "keys" => Dark ? "#FCD34D" : "#F59E0B",
        "sets" or "family" or "good" => Dark ? "#86EFAC" : "#22C55E",
        "keystores" or "ids" => Dark ? "#FDBA74" : "#F97316",
        "projects" => Dark ? "#FDA4AF" : "#F43F5E",
        "cloud" or "neon" => Dark ? "#D8B4FE" : "#A855F7",
        "cards" => Dark ? "#F9A8D4" : "#EC4899",
        "banks" => Dark ? "#BEF264" : "#65A30D",
        "upi" => Dark ? "#93C5FD" : "#2563EB",
        "passcodes" => Dark ? "#F0ABFC" : "#C026D3",
        "danger" => Dark ? "#FB7185" : "#E11D48",
        _ => Dark ? "#A3ACBA" : "#64748B",
    });

    /// <summary>The solid shade of a kind, deep enough for white on top, for tiles.</summary>
    public static Color Solid(string kind)
    {
        var was = Dark; Dark = false;
        var c = Tint(kind);
        Dark = was;
        return c;
    }

    // ---- Segoe Fluent Icons ----
    public static class G
    {
        public const string Home = "\uE80F", Shield = "\uEA18", Password = "\uE8D7", Recovery = "\uE8D4", Card = "\uE8C7", Bank = "\uE825",
            Pay = "\uE7BF", Dial = "\uE75F", Contact = "\uE77B", Id = "\uE779", Car = "\uE804", Tree = "\uE8B9", Folder = "\uE8B7",
            Doc = "\uE8A5", Key = "\uE192", Keystore = "\uE8D7", Cloud = "\uE753", Db = "\uE1D3", Health = "\uE95E", Bin = "\uE74D",
            Settings = "\uE713", Search = "\uE721", Bell = "\uEA8F", Lock = "\uE72E", Add = "\uE710", Copy = "\uE8C8", Eye = "\uE890",
            EyeOff = "\uED1A", Open = "\uE8A7", Refresh = "\uE72C", Sync = "\uE895", Check = "\uE73E", Warning = "\uE7BA", Chevron = "\uE76C",
            Globe = "\uE774", Zip = "\uF012", Code = "\uE943", Web = "\uE774", Phone = "\uE8EA", Server = "\uE968", Chart = "\uE9D9", Close = "\uE711",
            Edit = "\uE70F", Undo = "\uE7A7", More = "\uE712", Person = "\uE77B", Heart = "\uEB51", Unlink = "\uE8CD", ZoomIn = "\uE8A3", ZoomOut = "\uE71F",
            Fit = "\uE9A6", Target = "\uE81D", Mail = "\uE715", Info = "\uE946", Palette = "\uE790", Clock = "\uE823", Clipboard = "\uE77F", Restore = "\uE777";
    }

    public static string Glyph(string kind) => kind switch
    {
        "home" => G.Home, "codes" => G.Shield, "logins" => G.Password, "recovery" => G.Recovery, "cards" => G.Card, "banks" => G.Bank,
        "upi" => G.Pay, "passcodes" => G.Dial, "contacts" => G.Contact, "ids" => G.Id, "vehicles" => G.Car, "family" => G.Tree,
        "projects" => G.Folder, "sets" => G.Doc, "keys" => G.Key, "keystores" => G.Keystore, "neon" => G.Db, "alerts" => G.Bell, "bin" => G.Bin, "settings" => G.Settings,
        _ => G.Folder,
    };

    public static FontIcon Icon(string glyph, double size = 16, Brush? brush = null) =>
        new() { Glyph = glyph, FontFamily = Icons, FontSize = size, Foreground = brush ?? Muted };

    public static TextBlock T(string text, double size = 13, FontWeight? weight = null, Brush? brush = null, bool mono = false, bool wrap = false) => new()
    {
        Text = text, FontSize = size, FontWeight = weight ?? FontWeights.Normal, Foreground = brush ?? Ink,
        FontFamily = mono ? Mono : FontFor(weight ?? FontWeights.Normal), TextTrimming = wrap ? TextTrimming.None : TextTrimming.CharacterEllipsis,
        TextWrapping = wrap ? TextWrapping.Wrap : TextWrapping.NoWrap, VerticalAlignment = VerticalAlignment.Center,
    };

    public static FontWeight Bold => FontWeights.Bold;
    public static FontWeight Semi => FontWeights.SemiBold;
    public static FontWeight Heavy => FontWeights.ExtraBold;

    /// <summary>A glass card: rounded, see-through over the sky, a hairline edge.</summary>
    /// <summary>A glass card over the sky: rounded 20, set apart by space, no outline (as softCard on Android).</summary>
    public static Border Card(UIElement child, double padding = 16, double radius = 20) => new()
    {
        Child = child, Padding = new Thickness(padding), CornerRadius = new CornerRadius(radius), Background = Glass,
    };

    /// <summary>A row as its own floating glass card, rounded 16, a few pixels from the next: no lines between rows.</summary>
    public static Border Row(UIElement child) => new()
    {
        Child = child, Padding = new Thickness(12, 9, 14, 9), CornerRadius = new CornerRadius(16), Background = Glass,
    };

    /// <summary>A rounded square in a kind's solid colour with a white symbol: what a thing is, at a glance.</summary>
    public static Border Tile(string glyph, Color color, double size = 32, string? letter = null) => new()
    {
        Width = size, Height = size, CornerRadius = new CornerRadius(size * 0.28), Background = new SolidColorBrush(color),
        Child = letter != null
            ? new TextBlock { Text = letter, Foreground = B("#FFFFFF"), FontWeight = FontWeights.Bold, FontSize = size * 0.42, FontFamily = FontBold, HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Center }
            : new FontIcon { Glyph = glyph, FontFamily = Icons, FontSize = size * 0.5, Foreground = B("#FFFFFF") },
    };

    /// <summary>A tile for something with a name: its brand colour and first letter when known, else its kind's.</summary>
    public static Border NameTile(string kind, string name, string brandHex, double size = 28, string? logo = null)
    {
        if (!string.IsNullOrEmpty(brandHex) && !string.IsNullOrEmpty(logo) && Mark(logo, size * 0.54) is { } mark)
        {
            // The brand's own mark in white on its colour (dark on a light brand), as the phone's logo tiles.
            var c = C(brandHex);
            mark.Fill = (0.2126 * c.R + 0.7152 * c.G + 0.0722 * c.B) / 255 > 0.62 ? B("#161A22") : B("#FFFFFF");
            return new Border { Width = size, Height = size, CornerRadius = new CornerRadius(size * 0.28), Background = new SolidColorBrush(c), Child = mark };
        }
        if (!string.IsNullOrEmpty(brandHex)) return Tile("", C(brandHex), size, string.IsNullOrEmpty(name) ? "?" : name[..1].ToUpperInvariant());
        return Tile(Glyph(kind), Solid(kind), size);
    }

    /// <summary>A brand mark from SVG path data (a 24-unit box), fitted to a size; null if WinUI can't read it.</summary>
    public static Microsoft.UI.Xaml.Shapes.Path? Mark(string data, double size)
    {
        try
        {
            return new Microsoft.UI.Xaml.Shapes.Path
            {
                Data = (Geometry)Microsoft.UI.Xaml.Markup.XamlBindingHelper.ConvertValue(typeof(Geometry), data),
                Stretch = Stretch.Uniform, Width = size, Height = size, HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Center,
            };
        }
        catch (Exception) { return null; }
    }

    public static Button Btn(string text, string? glyph = null, bool primary = false, Action? click = null)
    {
        var row = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 6 };
        if (glyph != null) row.Children.Add(Icon(glyph, 14, primary ? OnAccent : Ink));
        row.Children.Add(T(text, 12.5, Bold, primary ? OnAccent : Ink));
        var b = new Button
        {
            Content = row, Height = 32, Padding = new Thickness(12, 0, 12, 0), CornerRadius = new CornerRadius(8),
            Background = primary ? new SolidColorBrush(Accent) : Glass2, BorderBrush = primary ? null : Line, BorderThickness = new Thickness(primary ? 0 : 1),
        };
        Microsoft.UI.Xaml.Automation.AutomationProperties.SetName(b, text);
        if (click != null) b.Click += (_, _) => click();
        return b;
    }

    public static Button IconBtn(string glyph, string tip, Action click, double size = 32, Brush? brush = null)
    {
        var b = new Button
        {
            Content = Icon(glyph, 15, brush ?? Muted), Width = size, Height = size, Padding = new Thickness(0),
            Background = new SolidColorBrush(Colors.Transparent), BorderThickness = new Thickness(0), CornerRadius = new CornerRadius(7),
        };
        ToolTipService.SetToolTip(b, tip);
        Microsoft.UI.Xaml.Automation.AutomationProperties.SetName(b, tip);
        b.Click += (_, _) => click();
        return b;
    }

    /// <summary>A quiet heading in capitals, for groups and table columns.</summary>
    public static TextBlock Caps(string text) => new()
    {
        Text = text.ToUpperInvariant(), FontSize = 10.5, FontWeight = FontWeights.Bold, CharacterSpacing = 70, Foreground = Faint, FontFamily = FontBold,
    };

    public static Border Rule() => new() { Height = 1, Background = Line };

    /// <summary>A thin bar: how much of something is used. Amber near the limit, red at it.</summary>
    public static Grid Meter(double share, Color color, double width = 90, double height = 6)
    {
        share = Math.Clamp(share, 0, 1);
        var fill = share >= 1 ? Tint("danger") : share >= 0.8 ? Tint("keys") : color;
        var g = new Grid { Width = width, Height = height, VerticalAlignment = VerticalAlignment.Center };
        g.Children.Add(new Border { CornerRadius = new CornerRadius(height / 2), Background = Hover });
        if (share > 0) g.Children.Add(new Border { CornerRadius = new CornerRadius(height / 2), Background = new SolidColorBrush(fill), Width = Math.Max(height, width * share), HorizontalAlignment = HorizontalAlignment.Left });
        return g;
    }

    public static string Date(long millis) => millis <= 0 ? "" : DateTimeOffset.FromUnixTimeMilliseconds(millis).ToLocalTime().ToString("d MMM yyyy");

    public static string Ago(long millis)
    {
        if (millis <= 0) return "";
        var d = DateTimeOffset.UtcNow - DateTimeOffset.FromUnixTimeMilliseconds(millis);
        if (d.TotalMinutes < 1) return "just now";
        if (d.TotalMinutes < 60) return $"{(int)d.TotalMinutes} min ago";
        if (d.TotalHours < 24) return $"{(int)d.TotalHours} h ago";
        if (d.TotalDays < 30) return $"{(int)d.TotalDays} d ago";
        return Date(millis);
    }

    public static string Bytes(double b) => b >= 1e9 ? (b / 1e9 >= 10 ? $"{b / 1e9:0} GB" : $"{b / 1e9:0.0#} GB") : b >= 1e6 ? $"{b / 1e6:0} MB" : b >= 1e3 ? $"{b / 1e3:0} KB" : $"{b:0} B";

    public static string Hours(double seconds) => seconds / 3600 < 10 ? $"{seconds / 3600:0.#} h" : $"{seconds / 3600:0} h";

    /// <summary>"482 913": a code split in two halves.</summary>
    public static string Code(string code) => code.Length >= 6 ? code[..(code.Length / 2)] + " " + code[(code.Length / 2)..] : code;
}
