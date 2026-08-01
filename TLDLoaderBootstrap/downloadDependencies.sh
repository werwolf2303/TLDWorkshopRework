wget https://gitlab.com/KolbenLP/WorkshopTLDMods/-/raw/WorkshopDatabase8.6/Workshop/0Harmony.dll

wget https://gitlab.com/KolbenLP/WorkshopTLDMods/-/raw/WorkshopDatabase8.6/Workshop/TLDLoader.dll

TLD_INSTALL_PATH=~/.steam/steam/steamapps/common/The\ Long\ Drive
mkdir -p GameAssemblies
cp -r "$TLD_INSTALL_PATH/TheLongDrive_Data/Managed/." GameAssemblies/