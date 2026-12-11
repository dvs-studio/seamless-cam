using System;
using System.IO;
using System.Runtime.InteropServices;
using System.Text;

namespace SeamlessStudio.Pbr.Windows;

/// <summary>
/// Writes startup and renderer diagnostics outside the installation folder.
/// </summary>
public static class StartupDiagnostics
{
    private static readonly object Gate = new();

    public static string ResolveDataRoot(string? overrideRoot = null)
    {
        if (!string.IsNullOrWhiteSpace(overrideRoot))
            return overrideRoot;

        string localAppData = Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData);
        if (string.IsNullOrWhiteSpace(localAppData))
            localAppData = AppContext.BaseDirectory;

        return Path.Combine(localAppData, "SeamlessStudio", "PBR-WINDOWS");
    }

    public static string DataRootPath => ResolveDataRoot();

    public static string LogFilePath => Path.Combine(DataRootPath, "Logs", "startup.log");

    public static string WebView2UserDataFolder => Path.Combine(DataRootPath, "WebView2");

    public static string FormatEntry(string message, DateTimeOffset? timestamp = null)
    {
        DateTimeOffset ts = timestamp ?? DateTimeOffset.Now;
        return $"{ts:O} {message}{Environment.NewLine}";
    }

    public static void Initialize(string? logPathOverride = null)
    {
        LogToFile(logPathOverride ?? LogFilePath, "============================================================");
        LogToFile(logPathOverride ?? LogFilePath, "PBR-WINDOWS process started.");
        LogToFile(logPathOverride ?? LogFilePath, $"OS: {Environment.OSVersion}");
        LogToFile(logPathOverride ?? LogFilePath, $"Runtime: {RuntimeInformation.FrameworkDescription}");
        LogToFile(logPathOverride ?? LogFilePath, $"Process architecture: {RuntimeInformation.ProcessArchitecture}");
        LogToFile(logPathOverride ?? LogFilePath, $"64-bit process: {Environment.Is64BitProcess}");
        LogToFile(logPathOverride ?? LogFilePath, $"Base directory: {AppContext.BaseDirectory}");
        LogToFile(logPathOverride ?? LogFilePath, $"Command line: {Environment.CommandLine}");
    }

    public static void Log(string message) => LogToFile(LogFilePath, message);

    public static void LogException(string stage, Exception exception, string? logPathOverride = null)
    {
        ArgumentNullException.ThrowIfNull(exception);
        LogToFile(logPathOverride ?? LogFilePath, $"{stage}{Environment.NewLine}{exception}");
    }

    public static void LogToFile(string logPath, string message)
    {
        if (string.IsNullOrWhiteSpace(logPath)) return;
        try
        {
            string? directory = Path.GetDirectoryName(logPath);
            if (!string.IsNullOrWhiteSpace(directory))
                Directory.CreateDirectory(directory);

            lock (Gate)
            {
                File.AppendAllText(logPath, FormatEntry(message), Encoding.UTF8);
            }
        }
        catch
        {
            // Diagnostics must never prevent the editor from starting.
        }
    }
}
