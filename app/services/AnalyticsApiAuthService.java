package services;

import java.nio.charset.Charset;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import models.Account;
import play.Play;
import play.db.DB;

/**
 * Authenticates server-to-server Analytics data API requests.
 * Does not depend on the browser's Play session or SSO one-time-code table.
 *
 * Canonical string (UTF-8, LF separators, no trailing LF):
 * AICA-ANALYTICS-V1\nGET\n<resource>\n<workYear>\n<kukakuId>\n<accountId>\n<timestamp>\n<nonce>
 * resource: "ledger" or "options".
 * For options, kukakuId must be the empty string.
 * workYear is decimal or empty; ledger requires a nonempty year.
 * kukakuId is the exact decimal query value or empty (ledger requires nonempty).
 * nonce: 32 lowercase hexadecimal characters; timestamp: Unix seconds.
 * Signature: lowercase hex HMAC-SHA256 over canonical string.
 */
public final class AnalyticsApiAuthService {
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final long ALLOWED_SKEW_SECONDS = 60L;
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private AnalyticsApiAuthService() {}

    /** Returns verified accountId, or null when authentication/authorization fails. */
    public static String authenticate(String resource, String workYear, String kukakuId,
                                      String accountId, String timestamp, String nonce,
                                      String signature) {
        if (!"ledger".equals(resource) && !"options".equals(resource)) return null;
        if (!validYear(workYear, "ledger".equals(resource))) return null;
        if (!validKukaku(kukakuId, "ledger".equals(resource))) return null;
        if ("options".equals(resource) && !"".equals(kukakuId)) return null;
        if (accountId == null || accountId.length() == 0 || accountId.length() > 256 ||
            accountId.indexOf('\n') >= 0 || accountId.indexOf('\r') >= 0) return null;
        if (timestamp == null || !timestamp.matches("[0-9]{10,12}")) return null;
        if (nonce == null || !nonce.matches("[0-9a-f]{32}")) return null;
        if (signature == null || !signature.matches("[0-9a-f]{64}")) return null;

        long seconds;
        try { seconds = Long.parseLong(timestamp); }
        catch (NumberFormatException ex) { return null; }
        long now = System.currentTimeMillis() / 1000L;
        if (seconds < now - ALLOWED_SKEW_SECONDS || seconds > now + ALLOWED_SKEW_SECONDS) return null;

        String secret = Play.application().configuration().getString("analytics.api.authSecret");
        if (secret == null || secret.length() < 32) {
            play.Logger.error("analytics.api.authSecret is missing or too short");
            return null;
        }
        String canonical = "AICA-ANALYTICS-V1\nGET\n" + resource + "\n" + workYear + "\n" +
                           kukakuId + "\n" + accountId + "\n" + timestamp + "\n" + nonce;
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(UTF8), "HmacSHA256"));
            String expected = hex(mac.doFinal(canonical.getBytes(UTF8)));
            if (!MessageDigest.isEqual(expected.getBytes(UTF8), signature.getBytes(UTF8))) return null;
        } catch (Exception ex) {
            play.Logger.error("Analytics API signature verification failed", ex);
            return null;
        }

        // A single-use nonce is atomically reserved in PostgreSQL.
        // The primary key prevents two concurrent requests from reusing it.
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DB.getConnection();
            ps = conn.prepareStatement(
                "INSERT INTO analytics_api_nonce (nonce, expires_at) " +
                "VALUES (?, CURRENT_TIMESTAMP + INTERVAL '2 minutes')");
            ps.setString(1, nonce);
            ps.executeUpdate();
        } catch (SQLException ex) {
            // Includes duplicate nonce or database errors: fail closed.
            return null;
        } finally {
            if (ps != null) try { ps.close(); } catch (SQLException ignored) {}
            if (conn != null) try { conn.close(); } catch (SQLException ignored) {}
        }

        Account account = Account.getAccount(accountId);
        if (AnalyticsFarmAccess.authorizedFarmId(account) == null) return null;
        return account.accountId;
    }

    private static boolean validYear(String value, boolean required) {
        if (value == null) return false;
        if (value.length() == 0) return !required;
        return value.matches("[0-9]{1,4}");
    }

    private static boolean validKukaku(String value, boolean required) {
        if (value == null) return false;
        if (value.length() == 0) return !required;
        return value.matches("-?[0-9]{1,16}(\\.[0-9]{1,8})?");
    }

    private static String hex(byte[] bytes) {
        char[] out = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            out[2 * i] = HEX[(bytes[i] >>> 4) & 15];
            out[2 * i + 1] = HEX[bytes[i] & 15];
        }
        return new String(out);
    }
}
