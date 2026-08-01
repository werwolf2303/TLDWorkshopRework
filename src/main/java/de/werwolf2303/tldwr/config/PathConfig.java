package de.werwolf2303.tldwr.config;

import com.google.gson.annotations.SerializedName;

public class PathConfig {
    @SerializedName("TLDPath")
    public String tldPath;

    @SerializedName("TLDUserPath")
    public String tldUserPath;

    @SerializedName("SteamPath")
    public String steamPath;
}
