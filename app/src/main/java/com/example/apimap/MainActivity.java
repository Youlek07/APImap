package com.example.apimap;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.ProgressBar;
import com.example.apimap.model.NominatimPlace;
import com.example.apimap.network.NominatimService;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.material.snackbar.Snackbar;
import org.osmdroid.config.Configuration;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Overlay;
import java.util.List;
import java.util.Locale;
import okhttp3.OkHttpClient;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public class MainActivity extends AppCompatActivity {

    private MapView mapView;
    private EditText searchEditText;
    private ProgressBar progressBar;
    private FloatingActionButton myLocationButton;
    private FusedLocationProviderClient fusedLocationClient;
    private NominatimService service;
    private LocationCallback locationCallback;

    private static final int LOCATION_PERMISSION_REQUEST = 101;
    private static final double DEFAULT_LAT = 52.733584;
    private static final double DEFAULT_LON = 15.238549;
    private static final double RADIUS_METERS = 5000;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Configuration.getInstance().setUserAgentValue(getPackageName());
        setContentView(R.layout.activity_main);

        findViewById(R.id.aboutButton).setOnClickListener(v -> startActivity(new Intent(this, AboutActivity.class)));

        mapView = findViewById(R.id.mapView);
        mapView.setBuiltInZoomControls(true);
        mapView.setMultiTouchControls(true);
        mapView.setMinZoomLevel(4.0);
        mapView.setMaxZoomLevel(25.0);
        mapView.setHorizontalMapRepetitionEnabled(false);
        mapView.setVerticalMapRepetitionEnabled(false);
        mapView.setScrollableAreaLimitLatitude(85.0, -85.0, 0);
        mapView.getController().setZoom(15.0);
        mapView.getController().setCenter(new GeoPoint(DEFAULT_LAT, DEFAULT_LON));

        searchEditText = findViewById(R.id.searchEditText);
        progressBar = findViewById(R.id.progressBar);
        myLocationButton = findViewById(R.id.myLocationButton);
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

        OkHttpClient client = new OkHttpClient.Builder()
                .addInterceptor(chain -> chain.proceed(
                    chain.request().newBuilder()
                    .header("User-Agent", "ApiMapApp/1.0 (student project; youlek2404@gmail.com)")
                    .build())).build();

        Retrofit retrofit = new Retrofit.Builder()
                .baseUrl("https://nominatim.openstreetmap.org/")
                .client(client)
                .addConverterFactory(GsonConverterFactory.create())
                .build();

        service = retrofit.create(NominatimService.class);

        findViewById(R.id.searchButton).setOnClickListener(v -> {
            String query = searchEditText.getText().toString().trim();
            if (!query.isEmpty()) {
                performSearch(query);
            }
        });

        myLocationButton.setOnClickListener(v -> checkLocationPermissionAndLocate());
    }

    private void startLocationUpdates() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return;

        LocationRequest request = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 3000).setMinUpdateIntervalMillis(1000).build();

        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(LocationResult locationResult) {
                if (locationResult == null) return;
                android.location.Location location = locationResult.getLastLocation();
                if (location == null) return;

                GeoPoint userPoint = new GeoPoint(location.getLatitude(), location.getLongitude());

                mapView.getOverlays().removeIf(overlay -> overlay instanceof Marker && "Tu jesteś!".equals(((Marker) overlay).getTitle()));

                Marker userMarker = new Marker(mapView);
                userMarker.setPosition(userPoint);
                userMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
                userMarker.setTitle("Tu jesteś!");
                userMarker.setSnippet("Twoja aktualna lokalizacja");
                userMarker.setIcon(getResources().getDrawable(R.drawable.person_marker, null));
                mapView.getOverlays().add(0, userMarker);

                mapView.invalidate();
            }
        };

        fusedLocationClient.requestLocationUpdates(request, locationCallback, getMainLooper());
    }

    private void performSearch(String query) {
        progressBar.setVisibility(View.VISIBLE);

        boolean hasPermission =
                ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                        ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;

        if (hasPermission) {
            fusedLocationClient.getLastLocation().addOnSuccessListener(location -> {
                final double userLat = location != null ? location.getLatitude() : DEFAULT_LAT;
                final double userLon = location != null ? location.getLongitude() : DEFAULT_LON;
                doSearch(query, userLat, userLon);
            });
        } else {
            doSearch(query, DEFAULT_LAT, DEFAULT_LON);
        }
    }

    private void doSearch(String query, double userLat, double userLon) {
        double delta = 0.05;
        String viewbox = String.format(Locale.US, "%.6f,%.6f,%.6f,%.6f",userLon - delta, userLat + delta, userLon + delta, userLat - delta);

        Call<List<NominatimPlace>> call = service.searchPlaces(query, "json", 50, viewbox, 1);

        call.enqueue(new Callback<List<NominatimPlace>>() {
            @Override
            public void onResponse(Call<List<NominatimPlace>> call, Response<List<NominatimPlace>> response) {
                progressBar.setVisibility(View.GONE);


                if (!response.isSuccessful() || response.body() == null) {
                    showSnackbar("Błąd serwera");
                    return;
                }

                List<NominatimPlace> allPlaces = response.body();

                if (allPlaces.isEmpty()) {
                    showSnackbar("Brak wyników w Twojej okolicy");
                    return;
                }

                mapView.getOverlays().clear();

                GeoPoint userPoint = new GeoPoint(userLat, userLon);
                Marker userMarker = new Marker(mapView);
                userMarker.setPosition(userPoint);
                userMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
                userMarker.setTitle("Tu jesteś!");
                userMarker.setSnippet("Twoja aktualna lokalizacja");
                userMarker.setIcon(getResources().getDrawable(R.drawable.person_marker, null));
                mapView.getOverlays().add(userMarker);

                GeoPoint closestPoint = null;
                double closestDistance = Double.MAX_VALUE;

                for (NominatimPlace place : allPlaces) {
                    try {
                        double lat = Double.parseDouble(place.lat);
                        double lon = Double.parseDouble(place.lon);
                        GeoPoint point = new GeoPoint(lat, lon);

                        double distance = point.distanceToAsDouble(userPoint);

                        if (distance > RADIUS_METERS) continue;

                        if (distance < closestDistance) {
                            closestDistance = distance;
                            closestPoint = point;
                        }

                        Marker marker = new Marker(mapView);
                        marker.setPosition(point);
                        marker.setTitle(place.name != null && !place.name.isEmpty() ? place.name : place.displayName);
                        marker.setSnippet(place.displayName);
                        marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
                        marker.setIcon(getResources().getDrawable(R.drawable.place_marker, null));
                        mapView.getOverlays().add(marker);

                    }
                    catch (NumberFormatException e) {
                        e.printStackTrace();
                    }
                }

                final GeoPoint finalClosestPoint = closestPoint;
                if (finalClosestPoint != null) {
                    mapView.getController().animateTo(finalClosestPoint, 20.0, 1000L);

                    mapView.postDelayed(() -> {
                        for (Overlay overlay : mapView.getOverlays()) {
                            if (overlay instanceof Marker) {
                                Marker m = (Marker) overlay;
                                if (m.getPosition().equals(finalClosestPoint)) {
                                    m.showInfoWindow();
                                    break;
                                }
                            }
                        }
                    }, 1100L);
                } else {
                    mapView.getController().animateTo(userPoint, 20.0, 1000L);
                }

                mapView.invalidate();
            }

            @Override
            public void onFailure(Call<List<NominatimPlace>> call, Throwable t) {
                progressBar.setVisibility(View.GONE);
                showSnackbar("Błąd sieci: " + t.getMessage());
            }
        });
    }

    private void checkLocationPermissionAndLocate() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION},
                    LOCATION_PERMISSION_REQUEST);
        } else {
            locateUser();
        }
    }

    private void locateUser() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
                ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            showLocationOnMap(DEFAULT_LAT, DEFAULT_LON, "Lokalizacja domyślna");
            return;
        }

        fusedLocationClient.getLastLocation().addOnSuccessListener(location -> {
            if (location != null) {
                showLocationOnMap(location.getLatitude(), location.getLongitude(), "Tu jesteś!");
            } else {
                showLocationOnMap(DEFAULT_LAT, DEFAULT_LON, "Lokalizacja domyślna");
            }
        });
    }

    private void showLocationOnMap(double lat, double lon, String title) {
        GeoPoint point = new GeoPoint(lat, lon);
        Marker marker = new Marker(mapView);
        marker.setPosition(point);
        marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
        marker.setTitle(title);
        marker.setIcon(getResources().getDrawable(R.drawable.person_marker, null));

        mapView.getOverlays().clear();
        mapView.getOverlays().add(marker);
        mapView.getController().animateTo(point, 20.0, 1000L);
        mapView.invalidate();
    }

    @Override
    protected void onResume() {
        super.onResume();
        mapView.onResume();
        startLocationUpdates();
    }

    @Override
    protected void onPause() {
        super.onPause();
        mapView.onPause();
        if (locationCallback != null) {
            fusedLocationClient.removeLocationUpdates(locationCallback);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == LOCATION_PERMISSION_REQUEST && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            locateUser();
            startLocationUpdates();
        } else {
            showSnackbar("Brak uprawnień - używam lokalizacji domyślnej (ZSEGW)");
            showLocationOnMap(DEFAULT_LAT, DEFAULT_LON, "Lokalizacja domyślna");
        }
    }

    private void showSnackbar(String message) {
        Snackbar.make(findViewById(android.R.id.content), message, Snackbar.LENGTH_LONG).show();
    }
}