package com.gezgin.common.geo;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.IntegrationTestBase;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/** ARCHITECTURE section 3.4: the SQL distance expression used for ordering agrees with the Java helper. */
class GeoSqlAgreementIT extends IntegrationTestBase {

    @Autowired
    private JdbcClient jdbcClient;

    private double sqlDistance(double lat, double lng, double rowLat, double rowLng) {
        return jdbcClient.sql("SELECT " + GeoSql.distanceMeters("v.la", "v.lo")
                        + " FROM (SELECT CAST(:rowLat AS double precision) AS la, CAST(:rowLng AS double precision) AS lo) v")
                .param("lat", lat).param("lng", lng).param("rowLat", rowLat).param("rowLng", rowLng)
                .query(Double.class).single();
    }

    @Test
    void sqlAndJavaAgreeOnRandomPairsAndEdgeCases() {
        Random random = new Random(2026);
        for (int i = 0; i < 300; i++) {
            double lat1 = random.nextDouble() * 180 - 90;
            double lng1 = random.nextDouble() * 360 - 180;
            double lat2 = random.nextDouble() * 180 - 90;
            double lng2 = random.nextDouble() * 360 - 180;
            assertThat(sqlDistance(lat1, lng1, lat2, lng2))
                    .as("%s,%s -> %s,%s", lat1, lng1, lat2, lng2)
                    .isCloseTo(GeoDistance.meters(lat1, lng1, lat2, lng2), org.assertj.core.data.Offset.offset(1e-3));
        }
        List<double[]> edges = List.of(
                new double[] {41.0054, 28.9768, 41.0054, 28.9768},
                new double[] {0, 0, 0, 180},
                new double[] {90, 0, -90, 0},
                new double[] {41.0086, 28.9802, 41.0054, 28.9768},
                new double[] {0, 179.9, 0, -179.9});
        for (double[] e : edges) {
            assertThat(sqlDistance(e[0], e[1], e[2], e[3]))
                    .isCloseTo(GeoDistance.meters(e[0], e[1], e[2], e[3]), org.assertj.core.data.Offset.offset(1e-3));
        }
    }

    @Test
    void theSqlOrderingOfSeededPlacesEqualsTheOrderingByTheJavaHelper() {
        double lat = 41.0150;
        double lng = 28.9790;
        List<String> bySql = jdbcClient.sql("SELECT external_id FROM place WHERE provider = 'SEED' ORDER BY "
                        + GeoSql.distanceMeters("latitude", "longitude") + ", id")
                .param("lat", lat).param("lng", lng).query(String.class).list();
        List<String> byJava = jdbc.query("SELECT external_id, latitude, longitude FROM place WHERE provider = 'SEED'",
                        (rs, n) -> new Object[] {rs.getString(1), rs.getDouble(2), rs.getDouble(3)}).stream()
                .sorted(java.util.Comparator.comparingDouble(
                        (Object[] row) -> GeoDistance.meters(lat, lng, (double) row[1], (double) row[2])))
                .map(row -> (String) row[0]).toList();

        assertThat(bySql).hasSize(25).containsExactlyElementsOf(byJava);
    }

    @Test
    void theBoundingBoxPredicateNeverDropsAPlaceThatTheExactDistanceKeeps() {
        double lat = 41.0054;
        double lng = 28.9768;
        for (int radius : new int[] {300, 1000, 5000, 100_000, 2_000_000}) {
            BoundingBox box = BoundingBox.around(lat, lng, radius);
            int exact = jdbcClient.sql("SELECT count(*) FROM place WHERE "
                            + GeoSql.distanceMeters("latitude", "longitude") + " <= :radius")
                    .param("lat", lat).param("lng", lng).param("radius", radius).query(Integer.class).single();
            int boxed = jdbcClient.sql("SELECT count(*) FROM (SELECT * FROM place WHERE "
                            + GeoSql.boxPredicate("latitude", "longitude", box) + ") b WHERE "
                            + GeoSql.distanceMeters("latitude", "longitude") + " <= :radius")
                    .param("lat", lat).param("lng", lng).param("radius", radius)
                    .param("minLat", box.minLatitude()).param("maxLat", box.maxLatitude())
                    .param("minLng", box.minLongitude()).param("maxLng", box.maxLongitude())
                    .query(Integer.class).single();
            assertThat(boxed).as("radius %s", radius).isEqualTo(exact);
        }
    }
}
