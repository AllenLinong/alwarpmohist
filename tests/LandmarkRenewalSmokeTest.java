import com.alwarp.util.LandmarkRenewal;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

public class LandmarkRenewalSmokeTest {
    public static void main(String[] args) {
        Instant now = Instant.parse("2026-11-24T00:00:00Z");
        LandmarkRenewal renewal = new LandmarkRenewal(7, 50, 1000);
        Instant remaining56 = now.plus(56, ChronoUnit.DAYS);
        check(renewal.limitDays() == 57, "7 + 50 threshold");
        check(renewal.permits(now, remaining56, 1), "56 days allows one more period");
        check(!renewal.permits(now, remaining56, 2), "56 days rejects a second queued period");
        check(renewal.expirationAfter(now, remaining56, 1).equals(now.plus(63, ChronoUnit.DAYS)), "56 + 7 is 63");
        check(!renewal.permits(now, now.plus(57, ChronoUnit.DAYS), 1), "57 days blocks renewal");
        Instant expired = now.minus(8, ChronoUnit.HOURS);
        check(renewal.expirationAfter(now, expired, 2).equals(now.plus(14, ChronoUnit.DAYS)), "expired term starts now");
        check(renewal.totalCost(2) == 2000, "price is per period");
        check(new LandmarkRenewal(7, 30, 1000).limitDays() == 37, "default extra days");
        System.out.println("Landmark renewal thresholds, periods and price passed");
    }

    private static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }
}
