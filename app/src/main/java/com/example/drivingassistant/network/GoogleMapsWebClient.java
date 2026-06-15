package com.example.drivingassistant.network;

import android.location.Location;
import android.text.Html;

import com.example.drivingassistant.location.HazardFeature;
import com.google.android.gms.maps.model.LatLng;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

public class GoogleMapsWebClient {
    private static final String ROADS_SPEED_LIMITS_URL = "https://roads.googleapis.com/v1/speedLimits";
    private static final String DIRECTIONS_URL = "https://maps.googleapis.com/maps/api/directions/json";
    private static final double MPH_TO_KPH = 1.60934d;

    private final String apiKey;
    private final OkHttpClient okHttpClient;

    public GoogleMapsWebClient(String apiKey) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        okHttpClient = new OkHttpClient.Builder().build();
    }

    public String apiKey() {
        return apiKey;
    }

    public SpeedLimitResult fetchSpeedLimit(Location location) throws IOException {
        HttpUrl url = Objects.requireNonNull(HttpUrl.parse(ROADS_SPEED_LIMITS_URL))
                .newBuilder()
                .addQueryParameter("path", formatLatLng(location.getLatitude(), location.getLongitude()))
                .addQueryParameter("key", apiKey)
                .build();
        JSONObject json = getJson(url);
        JSONArray speedLimits = json.optJSONArray("speedLimits");
        if (speedLimits == null || speedLimits.length() == 0) {
            return null;
        }
        JSONObject first = speedLimits.optJSONObject(0);
        if (first == null) {
            return null;
        }
        double rawLimit = first.optDouble("speedLimit", -1d);
        if (rawLimit <= 0d) {
            return null;
        }
        String units = first.optString("units", "KPH");
        int limitKph = (int) Math.round("MPH".equalsIgnoreCase(units) ? rawLimit * MPH_TO_KPH : rawLimit);
        String roadName = first.optString("placeId", null);
        return new SpeedLimitResult(limitKph, roadName);
    }

    public RouteResult fetchRoute(Location origin, String destination) throws IOException {
        HttpUrl url = Objects.requireNonNull(HttpUrl.parse(DIRECTIONS_URL))
                .newBuilder()
                .addQueryParameter("origin", formatLatLng(origin.getLatitude(), origin.getLongitude()))
                .addQueryParameter("destination", destination)
                .addQueryParameter("mode", "driving")
                .addQueryParameter("alternatives", "false")
                .addQueryParameter("key", apiKey)
                .build();
        JSONObject json = getJson(url);
        String status = json.optString("status");
        if (!"OK".equals(status)) {
            throw new IOException("Directions API returned " + status);
        }

        JSONArray routes = json.optJSONArray("routes");
        if (routes == null || routes.length() == 0) {
            throw new IOException("No route found");
        }
        JSONObject route = routes.optJSONObject(0);
        if (route == null) {
            throw new IOException("No route found");
        }

        String summary = route.optString("summary", "Route");
        JSONObject overviewPolyline = route.optJSONObject("overview_polyline");
        List<LatLng> polyline = new ArrayList<>();
        if (overviewPolyline != null) {
            polyline = PolylineDecoder.decode(overviewPolyline.optString("points", ""));
        }

        RouteTiming timing = extractTiming(route);
        List<HazardFeature> hazards = extractHazards(route);
        return new RouteResult(polyline, hazards, summary, timing.durationText, timing.distanceText, timing.etaText);
    }

    private JSONObject getJson(HttpUrl url) throws IOException {
        Request request = new Request.Builder().url(url).get().build();
        try (Response response = okHttpClient.newCall(request).execute()) {
            ResponseBody body = response.body();
            String text = body == null ? "" : body.string();
            if (!response.isSuccessful()) {
                throw new IOException("HTTP " + response.code() + ": " + text);
            }
            try {
                return new JSONObject(text);
            } catch (JSONException e) {
                throw new IOException("Invalid JSON response", e);
            }
        }
    }

    private List<HazardFeature> extractHazards(JSONObject route) {
        List<HazardFeature> hazards = new ArrayList<>();
        JSONArray legs = route.optJSONArray("legs");
        if (legs == null) {
            return hazards;
        }
        for (int legIndex = 0; legIndex < legs.length(); legIndex++) {
            JSONObject leg = legs.optJSONObject(legIndex);
            if (leg == null) {
                continue;
            }
            JSONArray steps = leg.optJSONArray("steps");
            if (steps == null) {
                continue;
            }
            for (int stepIndex = 0; stepIndex < steps.length(); stepIndex++) {
                JSONObject step = steps.optJSONObject(stepIndex);
                if (step == null) {
                    continue;
                }
                HazardFeature.Type type = detectHazardType(step);
                if (type == null) {
                    continue;
                }
                JSONObject endLocation = step.optJSONObject("end_location");
                if (endLocation == null) {
                    continue;
                }
                LatLng point = new LatLng(endLocation.optDouble("lat"), endLocation.optDouble("lng"));
                String title = titleFor(type);
                String id = String.format(Locale.US, "%s-%d-%d", type.name(), legIndex, stepIndex);
                hazards.add(new HazardFeature(id, type, point, title, "directions"));
            }
        }
        return hazards;
    }

    private RouteTiming extractTiming(JSONObject route) {
        JSONArray legs = route.optJSONArray("legs");
        if (legs == null || legs.length() == 0) {
            return new RouteTiming("", "", "");
        }
        int totalSeconds = 0;
        int totalMeters = 0;
        String firstDuration = "";
        String firstDistance = "";
        for (int i = 0; i < legs.length(); i++) {
            JSONObject leg = legs.optJSONObject(i);
            if (leg == null) {
                continue;
            }
            JSONObject duration = leg.optJSONObject("duration");
            JSONObject distance = leg.optJSONObject("distance");
            if (duration != null) {
                totalSeconds += duration.optInt("value", 0);
                if (firstDuration.isEmpty()) {
                    firstDuration = duration.optString("text", "");
                }
            }
            if (distance != null) {
                totalMeters += distance.optInt("value", 0);
                if (firstDistance.isEmpty()) {
                    firstDistance = distance.optString("text", "");
                }
            }
        }
        String durationText = totalSeconds > 0 ? formatDuration(totalSeconds, firstDuration) : firstDuration;
        String distanceText = totalMeters > 0 ? formatDistance(totalMeters, firstDistance) : firstDistance;
        String etaText = "";
        if (totalSeconds > 0) {
            long arrivalMillis = System.currentTimeMillis() + totalSeconds * 1000L;
            etaText = DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(arrivalMillis));
        }
        return new RouteTiming(durationText, distanceText, etaText);
    }

    private String formatDuration(int seconds, String fallback) {
        if (seconds <= 0) {
            return fallback;
        }
        int minutes = Math.max(1, Math.round(seconds / 60f));
        if (minutes < 60) {
            return minutes + " min";
        }
        int hours = minutes / 60;
        int remainingMinutes = minutes % 60;
        return remainingMinutes == 0 ? hours + " hr" : hours + " hr " + remainingMinutes + " min";
    }

    private String formatDistance(int meters, String fallback) {
        if (meters <= 0) {
            return fallback;
        }
        if (meters < 1000) {
            return meters + " m";
        }
        return String.format(Locale.US, "%.1f km", meters / 1000d);
    }

    private HazardFeature.Type detectHazardType(JSONObject step) {
        String maneuver = step.optString("maneuver", "").toLowerCase(Locale.US);
        String instructions = stripHtml(step.optString("html_instructions", "")).toLowerCase(Locale.US);
        String combined = maneuver + " " + instructions;
        if (combined.contains("roundabout")) {
            return HazardFeature.Type.ROUNDABOUT;
        }
        if (combined.contains("traffic light") || combined.contains("lights")) {
            return HazardFeature.Type.TRAFFIC_LIGHT;
        }
        if (combined.contains("speed bump") || combined.contains("speed hump")) {
            return HazardFeature.Type.SPEED_BUMP;
        }
        return null;
    }

    private String stripHtml(String html) {
        if (html == null) {
            return "";
        }
        return Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY).toString();
    }

    private String titleFor(HazardFeature.Type type) {
        switch (type) {
            case ROUNDABOUT:
                return "Roundabout ahead";
            case TRAFFIC_LIGHT:
                return "Traffic lights ahead";
            case SPEED_BUMP:
                return "Speed bump ahead";
            default:
                return "Hazard ahead";
        }
    }

    private String formatLatLng(double lat, double lng) {
        return String.format(Locale.US, "%.6f,%.6f", lat, lng);
    }

    private static final class RouteTiming {
        final String durationText;
        final String distanceText;
        final String etaText;

        RouteTiming(String durationText, String distanceText, String etaText) {
            this.durationText = durationText;
            this.distanceText = distanceText;
            this.etaText = etaText;
        }
    }
}
