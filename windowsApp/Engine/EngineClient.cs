using System.Collections.Concurrent;
using System.Diagnostics;
using System.Text;
using System.Text.Json;
using System.Text.Json.Nodes;

namespace Akashic.Engine;

/// <summary>
/// The Kotlin core, run hidden beside the app: the vault, its encryption, sync and every service.
/// One JSON line a request on its stdin, one JSON line an answer on its stdout.
/// </summary>
public sealed class EngineClient : IDisposable
{
    private readonly Process _process;
    private readonly ConcurrentDictionary<long, TaskCompletionSource<JsonNode?>> _waiting = new();
    private readonly SemaphoreSlim _write = new(1, 1);
    private long _next;

    /// <summary>Something changed without being asked: "vault", "lock", "alerts" or "sync".</summary>
    public event Action<string>? Changed;

    /// <summary>The engine stopped: its reason, for the window to say.</summary>
    public event Action<string>? Stopped;

    private EngineClient(Process process)
    {
        _process = process;
        _ = Task.Run(ReadLoop);
        _ = Task.Run(async () =>
        {
            var err = new StringBuilder();
            while (await _process.StandardError.ReadLineAsync() is { } line)
            {
                Debug.WriteLine("[engine] " + line);
                if (err.Length < 4000) err.AppendLine(line);
            }
        });
    }

    /// <summary>
    /// Starts the engine. It is found in AKASHIC_ENGINE, in "engine" beside this app, or in a
    /// build of desktopApp above it. <paramref name="dataDir"/> keeps a test run off the real vault.
    /// </summary>
    public static EngineClient Start(string? dataDir)
    {
        var exe = Find() ?? throw new FileNotFoundException("The \"engine\" folder isn't beside AkashicVault.exe: keep the whole Akashic Vault folder together. From source, run :desktopApp:createDistributable or set AKASHIC_ENGINE.");
        var info = new ProcessStartInfo(exe)
        {
            UseShellExecute = false,
            RedirectStandardInput = true,
            RedirectStandardOutput = true,
            RedirectStandardError = true,
            CreateNoWindow = true,
            StandardOutputEncoding = Encoding.UTF8,
            StandardErrorEncoding = Encoding.UTF8,
            StandardInputEncoding = new UTF8Encoding(false),
            WorkingDirectory = Path.GetDirectoryName(exe)!,
        };
        info.ArgumentList.Add("--engine");
        if (!string.IsNullOrWhiteSpace(dataDir)) { info.ArgumentList.Add("--data"); info.ArgumentList.Add(dataDir); }
        var p = Process.Start(info) ?? throw new InvalidOperationException("The Akashic engine didn't start.");
        // The engine goes with the app, also when the app is killed.
        JobObject.Attach(p);
        return new EngineClient(p);
    }

    private static string? Find()
    {
        var env = Environment.GetEnvironmentVariable("AKASHIC_ENGINE");
        if (!string.IsNullOrWhiteSpace(env) && File.Exists(env)) return env;
        var here = AppContext.BaseDirectory;
        var beside = Path.Combine(here, "engine", "Akashic Vault.exe");
        if (File.Exists(beside)) return beside;
        for (var dir = new DirectoryInfo(here); dir != null; dir = dir.Parent)
        {
            var dev = Path.Combine(dir.FullName, "desktopApp", "build", "compose", "binaries", "main", "app", "Akashic Vault", "Akashic Vault.exe");
            if (File.Exists(dev)) return dev;
        }
        return null;
    }

    private async Task ReadLoop()
    {
        try
        {
            while (await _process.StandardOutput.ReadLineAsync() is { } line)
            {
                if (string.IsNullOrWhiteSpace(line)) continue;
                JsonNode? node;
                try { node = JsonNode.Parse(line); } catch (JsonException) { continue; }
                if (node is not JsonObject o) continue;
                if (o["ev"] is JsonValue ev) { Changed?.Invoke(ev.GetValue<string>()); continue; }
                var id = o["id"]?.GetValue<long>() ?? -1;
                if (!_waiting.TryRemove(id, out var wait)) continue;
                if (o["err"] is JsonValue err) wait.TrySetException(new EngineException(err.GetValue<string>()));
                else wait.TrySetResult(o["r"]?.DeepClone());
            }
        }
        catch (Exception) { }
        foreach (var w in _waiting.Values) w.TrySetException(new EngineException("The Akashic engine stopped."));
        _waiting.Clear();
        Stopped?.Invoke("The Akashic engine stopped.");
    }

    /// <summary>Asks the engine; the answer, or an <see cref="EngineException"/> with its reason.</summary>
    public async Task<JsonNode?> Call(string method, object? args = null, TimeSpan? timeout = null)
    {
        var id = Interlocked.Increment(ref _next);
        var wait = new TaskCompletionSource<JsonNode?>(TaskCreationOptions.RunContinuationsAsynchronously);
        _waiting[id] = wait;
        var line = new JsonObject { ["id"] = id, ["m"] = method, ["p"] = args == null ? new JsonObject() : JsonSerializer.SerializeToNode(args) }.ToJsonString();
        await _write.WaitAsync();
        try
        {
            await _process.StandardInput.WriteLineAsync(line);
            await _process.StandardInput.FlushAsync();
        }
        catch (Exception)
        {
            _waiting.TryRemove(id, out _);
            throw new EngineException("The Akashic engine stopped.");
        }
        finally { _write.Release(); }
        var done = await Task.WhenAny(wait.Task, Task.Delay(timeout ?? TimeSpan.FromSeconds(60)));
        if (done != wait.Task)
        {
            _waiting.TryRemove(id, out _);
            throw new EngineException("The Akashic engine took too long to answer " + method + ".");
        }
        return await wait.Task;
    }

    public void Dispose()
    {
        try { _process.StandardInput.Close(); } catch { }
        try { if (!_process.WaitForExit(3000)) _process.Kill(); } catch { }
    }
}

public sealed class EngineException(string message) : Exception(message);
