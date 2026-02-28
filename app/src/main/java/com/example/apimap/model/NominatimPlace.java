package com.example.apimap.model;

import com.google.gson.annotations.SerializedName;

public class NominatimPlace {

    @SerializedName("name")
    public String name;
    @SerializedName("lat")
    public String lat;

    @SerializedName("lon")
    public String lon;

    @SerializedName("display_name")
    public String displayName;
}