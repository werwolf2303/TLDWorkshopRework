#!/usr/bin/env bash
# Override the game location with: TLD_INSTALL_PATH=/path/to/game ./downloadDependencies.sh
set -e
cd "$(dirname "$0")"

wget -O 0Harmony.dll https://gitlab.com/KolbenLP/WorkshopTLDMods/-/raw/WorkshopDatabase8.6/Workshop/0Harmony.dll

wget -O TLDLoader.dll https://gitlab.com/KolbenLP/WorkshopTLDMods/-/raw/WorkshopDatabase8.6/Workshop/TLDLoader.dll

TLD_INSTALL_PATH="${TLD_INSTALL_PATH:-$HOME/.steam/steam/steamapps/common/The Long Drive}"
mkdir -p GameAssemblies
cp -r "$TLD_INSTALL_PATH/TheLongDrive_Data/Managed/." GameAssemblies/
