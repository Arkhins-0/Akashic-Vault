using Microsoft.UI.Xaml;

namespace Akashic;

public partial class App : Application
{
    private MainWindow? _window;

    public App()
    {
        InitializeComponent();
        UnhandledException += (_, e) => { e.Handled = true; System.Diagnostics.Debug.WriteLine(e.Exception); };
    }

    protected override void OnLaunched(LaunchActivatedEventArgs args)
    {
        // --data <folder> (or AKASHIC_DATA) opens a test vault, never the real one.
        var argv = Environment.GetCommandLineArgs();
        var at = Array.IndexOf(argv, "--data");
        var data = at >= 0 && at + 1 < argv.Length ? argv[at + 1] : Environment.GetEnvironmentVariable("AKASHIC_DATA");
        _window = new MainWindow(data);
        // --behind: a test run's window opens under the others and takes no focus, so it stays out of the way of work.
        if (Array.IndexOf(argv, "--behind") >= 0)
        {
            _window.AppWindow.Show(false);
            _window.AppWindow.MoveInZOrderAtBottom();
        }
        else _window.Activate();
    }
}
