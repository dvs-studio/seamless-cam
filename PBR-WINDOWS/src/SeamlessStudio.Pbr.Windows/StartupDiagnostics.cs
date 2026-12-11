using System;
using System.IO;
using System.Runtime.InteropServices;
using System.Text;

namespace SeamlessStudio.Pbr.Windows;

/// <summary>
/// Writes startup and renderer diagnostics outside the installation folder.
/// </summary>
internal static class StartupDiagnostics
{
    private static readonly object Gate = new();

    private static readonly string DataRoot = Path.Combine(
        Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
        "SeamlessStudio",
        "PBR-WINDOWS");

    public static string LogFilePath => Path.Combine(DataRoot, "Logs", "startup.log");

    public static string WebView2UserDataFolder => Path.Combine(DataRoot, "WebView2");

    public static void Initialize()
    {
        Log("============================================================");
        Log("PBR-WINDOWS process started.");
        Log($"OS: {Environment.OSVersion}");
        Log($"Runtime: {RuntimeInformation.FrameworkDescription}");
        Log($"Process architecture: {RuntimeInformation.ProcessArchitecture}");
        Log($"64-bit process: {Environment.Is64BitProcess}");
        Log($"Base directory: {AppContext.BaseDirectory}");
        Log($"Command line: {Environment.CommandLine}");
    }

    public static void Log(string message)
    {
        try
        {
            string? directory = Path.GetDirectoryName(LogFilePath);
            if (!string.IsNullOrWhiteSpace(directory))
                Directory.CreateDirectory(directory);

            lock (Gate)
            {
                File.AppendAllText(
                    LogFilePath,
                    $"{DateTimeOffset.Now:O} {message}{Environment.NewLine}",
                    Encoding.UTF8);
            }
        }
        catch
        {
            // Diagnostics must never prevent the editor from starting.
        }
    }

    public static void LogException(string stage, Exception exception)
    {
        Log($"{stage}{Environment.NewLine}{exception}");
    }
}
