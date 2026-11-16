#!/usr/bin/env bash
# Builds the Microsoft Store package: packaging/out/LinePOS_<version>_x64.msix
# Usage (Git Bash, from desktop/):  bash packaging/build-msix.sh [version]   e.g. 1.0.1.0
# The Store signs the package itself, so the .msix is uploaded unsigned to Partner Center.
set -euo pipefail
cd "$(dirname "$0")/.."
VERSION="${1:-1.0.0.0}"
[[ "$VERSION" =~ ^[0-9]+\.[0-9]+\.[0-9]+\.0$ ]] || { echo "Version must look like 1.2.3.0 (last part 0 for the Store)"; exit 1; }

export DOTNET_ROOT="${DOTNET_ROOT:-$LOCALAPPDATA/Microsoft/dotnet}"
export PATH="$DOTNET_ROOT:$PATH"

MAKEAPPX=$(ls -d "$USERPROFILE"/.nuget/packages/microsoft.windows.sdk.buildtools/*/bin/*/x64/makeappx.exe 2>/dev/null | tail -1 || true)
[ -n "$MAKEAPPX" ] || { echo "makeappx not found: restore the NuGet package Microsoft.Windows.SDK.BuildTools first"; exit 1; }

OUT=packaging/out
LAYOUT=$OUT/layout
rm -rf "$LAYOUT"; mkdir -p "$LAYOUT"

# Self-contained: the Store cannot install the .NET 8 desktop runtime for a packaged WPF app.
SHORTVER="${VERSION%.0}"
dotnet publish PosElectro.Desktop/PosElectro.Desktop.csproj -c Release -r win-x64 --self-contained true \
  -p:PublishSingleFile=false -p:Version="$SHORTVER" -o "$LAYOUT"

# Tests/debug leftovers never go into the package
rm -f "$LAYOUT"/*.pdb "$LAYOUT"/test_env.flag

cp -r packaging/Assets "$LAYOUT/Assets"
sed "s/Version=\"1.0.0.0\"/Version=\"$VERSION\"/" packaging/AppxManifest.xml > "$LAYOUT/AppxManifest.xml"

PKG="$OUT/LinePOS_${VERSION}_x64.msix"
rm -f "$PKG"
MSYS2_ARG_CONV_EXCL="*" MSYS_NO_PATHCONV=1 "$MAKEAPPX" pack /d "$(cygpath -w "$LAYOUT")" /p "$(cygpath -w "$PKG")" /o
ls -lh "$PKG"
