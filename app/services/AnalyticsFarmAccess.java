package services;

import java.math.BigDecimal;
import models.Account;
import models.Farm;

/** Model field reads isolated from Play Controller action bytecode enhancement. */
public final class AnalyticsFarmAccess {
    private AnalyticsFarmAccess() { }

    /** Returns the account's own farm ID, or null when access is denied. */
    public static BigDecimal authorizedFarmId(Account account) {
        if (account == null || account.deleteFlag != 0) return null;
        double farmId = account.farmId;
        if (farmId <= 0 || Double.isNaN(farmId) || Double.isInfinite(farmId)) return null;
        if (Farm.find.where().eq("farm_id", farmId).findUnique() == null) return null;
        return BigDecimal.valueOf(farmId);
    }
}
