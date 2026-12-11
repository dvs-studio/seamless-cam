using System.Windows;
using System.Windows.Threading;

namespace SeamlessStudio.Pbr.Windows;

public partial class App : Application
{
    private bool _startupSmoke;

    public App()
    {
        StartupDiagnostics.Initialize();
        DispatcherUnhandledException += App_DispatcherUnhandledException;
        AppDomain.CurrentDomain.UnhandledException += (_, args) =>
            StartupDiagnostics.Log($"FATAL unhandled application exception. IsTerminating={args.IsTerminating}{Environment.NewLine}{args.ExceptionObject}");
        TaskScheduler.UnobservedTaskException += (_, args) =>
        {
            StartupDiagnostics.LogException("Unobserved task exception", args.Exception);
            args.SetObserved();
        };
    }

    protected override void OnStartup(StartupEventArgs e)
    {
        base.OnStartup(e);
        _startupSmoke = e.Args.Any(arg =>
            string.Equals(arg, "--startup-smoke", StringComparison.OrdinalIgnoreCase));

        try
        {
            var window = new MainWindow();
            MainWindow = window;
            StartupDiagnostics.Log(_startupSmoke
                ? "STARTUP_SMOKE_PASS: MainWindow and its WPF/XAML visual tree were constructed."
                : "MainWindow and its WPF/XAML visual tree were constructed.");

            if (_startupSmoke)
            {
                Shutdown(0);
                return;
            }

            window.Show();
            StartupDiagnostics.Log("MainWindow.Show completed.");
        }
        catch (Exception ex)
        {
            StartupDiagnostics.LogException("FATAL: MainWindow construction or display failed", ex);
            if (!_startupSmoke)
            {
                MessageBox.Show(
                    $"Seamless Studio could not open its desktop window.\n\nDetails were written to:\n{StartupDiagnostics.LogFilePath}",
                    "Seamless Studio startup error",
                    MessageBoxButton.OK,
                    MessageBoxImage.Error);
            }
            else
            {
                StartupDiagnostics.Log("STARTUP_SMOKE_FAIL: failure logged without a modal dialog.");
            }
            Shutdown(1);
        }
    }

    protected override void OnExit(ExitEventArgs e)
    {
        StartupDiagnostics.Log($"Application exiting with code {e.ApplicationExitCode}.");
        base.OnExit(e);
    }

    private void App_DispatcherUnhandledException(object sender, DispatcherUnhandledExceptionEventArgs e)
    {
        StartupDiagnostics.LogException("Unhandled WPF dispatcher exception", e.Exception);
        if (!_startupSmoke)
        {
            MessageBox.Show(
                $"An unexpected desktop error occurred.\n\nDetails were written to:\n{StartupDiagnostics.LogFilePath}",
                "Seamless Studio error",
                MessageBoxButton.OK,
                MessageBoxImage.Error);
        }

        // Keep Handled=false so a fatal dispatcher exception is not hidden.
    }
}
