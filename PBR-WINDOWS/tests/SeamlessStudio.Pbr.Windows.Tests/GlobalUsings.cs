// The Windows test project's SDK global imports do not expose these filesystem
// types consistently across the pinned .NET 10 runner, so make the dependency explicit.
global using System.IO;
