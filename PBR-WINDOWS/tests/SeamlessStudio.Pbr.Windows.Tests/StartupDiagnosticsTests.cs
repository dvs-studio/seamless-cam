using Xunit;

namespace SeamlessStudio.Pbr.Windows.Tests;

public sealed class StartupDiagnosticsTests : IDisposable
{
    private readonly string _tempDir = Path.Combine(Path.GetTempPath(), "ss-diag-tests-" + Guid.NewGuid().ToString("N")[..8]);

    public StartupDiagnosticsTests() => Directory.CreateDirectory(_tempDir);

    public void Dispose()
    {
        if (Directory.Exists(_tempDir))
            try { Directory.Delete(_tempDir, recursive: true); } catch { }
    }

    [Fact]
    public void ResolveDataRootAndLogToFile_CreateMissingDirectoryAndRecordStageAndException()
    {
        string overrideRoot = Path.Combine(_tempDir, "SubRoot");
        Assert.Equal(overrideRoot, StartupDiagnostics.ResolveDataRoot(overrideRoot));

        string logPath = Path.Combine(overrideRoot, "Logs", "startup.log");
        StartupDiagnostics.Initialize(logPath);
        StartupDiagnostics.LogException("Sample failure", new InvalidOperationException("Simulated error"), logPath);

        Assert.True(File.Exists(logPath));
        string content = File.ReadAllText(logPath);
        Assert.Contains("PBR-WINDOWS process started.", content);
        Assert.Contains("Sample failure", content);
        Assert.Contains("Simulated error", content);
    }
}
