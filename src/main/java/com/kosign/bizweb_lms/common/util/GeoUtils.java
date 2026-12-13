package com.kosign.bizweb_lms.common.util;

public class GeoUtils {

    private static final int EARTH_RADIUS = 6371000; // meters

    public static Double calculateDistanceInMeters(double companyLat, double companyLng, double userLat, double userLng) {

        validateCoordinate(companyLat, companyLng);
        validateCoordinate(userLat, userLng);

        double dLat = Math.toRadians(userLat - companyLat);
        double dLng = Math.toRadians(userLng - companyLng);

        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
                Math.cos(Math.toRadians(companyLat)) * Math.cos(Math.toRadians(userLat)) *
                        Math.sin(dLng / 2) * Math.sin(dLng / 2);

        if ( a < 0 ) a = 0;
        if ( a > 1 ) a = 1;

        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));

        return EARTH_RADIUS * c;
    }

    //
    public static void validateCoordinate(double lat, double lng) {
        if (lat < -90 || lat > 90 || lng < -180 || lng > 180) {
            throw new IllegalArgumentException("Invalid coordinates: Latitude must be [-90, 90], Longitude [-180, 180]");
        }
    }
}
