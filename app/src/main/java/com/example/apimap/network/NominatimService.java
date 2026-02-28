package com.example.apimap.network;

import com.example.apimap.model.NominatimPlace;
import java.util.List;
import retrofit2.Call;
import retrofit2.http.GET;
import retrofit2.http.Query;

public interface NominatimService {

    @GET("search")
    Call<List<NominatimPlace>> searchPlaces(
            @Query("q") String query,
            @Query("format") String format,
            @Query("limit") int limit,
            @Query("viewbox") String viewbox,
            @Query("bounded") int bounded
    );
}