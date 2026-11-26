package services;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.net.URI;
import java.nio.charset.Charset;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;

import models.Account;
import models.Farm;
import compornent.SessionCheckComponent;
import play.Play;
import play.db.DB;
import play.libs.Json;
import play.mvc.Controller;
import play.mvc.Result;
import play.mvc.Security;

import com.fasterxml.jackson.databind.node.ObjectNode;

/** AICA -> Analytics single-use SSO (Play 2.2.x, PostgreSQL). */
public class AnalyticsSsoService extends Controller {
    private static final SecureRandom RNG = new SecureRandom();
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private static String config(String key) {
        return Play.application().configuration().getString(key);
    }

    private static String sha256(String value) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(value.getBytes(UTF8));
            char[] out = new char[bytes.length * 2];
            for (int i = 0; i < bytes.length; i++) {
                out[i * 2] = HEX[(bytes[i] >>> 4) & 15];
                out[i * 2 + 1] = HEX[bytes[i] & 15];
            }
            return new String(out);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static String randomCode() {
        byte[] bytes = new byte[32];
        RNG.nextBytes(bytes);
        char[] out = new char[64];
        for (int i = 0; i < bytes.length; i++) {
            out[i * 2] = HEX[(bytes[i] >>> 4) & 15];
            out[i * 2 + 1] = HEX[bytes[i] & 15];
        }
        return new String(out);
    }

    public static Result launch() {
        Account sessionAccount = SessionCheckComponent.getUserInfoFromSession(request());
        if (sessionAccount == null) return redirect("/move");

        // Re-read account from DB; never trust cached farm/role information alone.
        Account account = Account.getAccount(sessionAccount.accountId);
        BigDecimal authorizedFarmId = AnalyticsFarmAccess.authorizedFarmId(account);
        if (authorizedFarmId == null) return forbidden("Analytics access denied");

        String callback = config("analytics.sso.callbackUrl");
        if (!validCallback(callback)) {
            return internalServerError("Analytics SSO is not configured");
        }

        String code = randomCode();
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DB.getConnection();
            ps = conn.prepareStatement(
                "INSERT INTO analytics_sso_code (code_hash, account_id, farm_id, expires_at) " +
                "VALUES (?, ?, ?, CURRENT_TIMESTAMP + INTERVAL '60 seconds')");
            ps.setString(1, sha256(code));
            ps.setString(2, account.accountId);
            ps.setBigDecimal(3, authorizedFarmId);
            ps.executeUpdate();
        } catch (SQLException ex) {
            play.Logger.error("Analytics SSO code creation failed", ex);
            return internalServerError("Analytics SSO unavailable");
        } finally {
            closeQuietly(ps);
            closeQuietly(conn);
        }
        try {
            response().setHeader("Cache-Control", "no-store");
            response().setHeader("Referrer-Policy", "no-referrer");
            return redirect(callback + "?code=" + URLEncoder.encode(code, "UTF-8"));
        } catch (Exception ex) {
            return internalServerError("Analytics SSO redirect failed");
        }
    }

    private static boolean validCallback(String callback) {
        if (callback == null) return false;
        try {
            URI uri = new URI(callback);
            if (uri.getUserInfo() != null || uri.getFragment() != null ||
                uri.getQuery() != null || uri.getHost() == null) return false;
            if ("https".equalsIgnoreCase(uri.getScheme())) return true;
            return "http".equalsIgnoreCase(uri.getScheme()) &&
                ("localhost".equalsIgnoreCase(uri.getHost()) ||
                 "127.0.0.1".equals(uri.getHost()) ||
                 "::1".equals(uri.getHost()));
        } catch (Exception ex) {
            return false;
        }
    }

    /** POST /analytics/sso/exchange, application/x-www-form-urlencoded: code=... */
    public static Result exchange() {
        response().setHeader("Cache-Control", "no-store");
        String expectedSecret = config("analytics.sso.exchangeSecret");
        String suppliedSecret = request().getHeader("X-Analytics-Exchange-Secret");
        if (expectedSecret == null || expectedSecret.length() < 32 || suppliedSecret == null ||
            !MessageDigest.isEqual(expectedSecret.getBytes(UTF8), suppliedSecret.getBytes(UTF8))) {
            return unauthorized("Unauthorized");
        }
        Map<String, String[]> form = request().body().asFormUrlEncoded();
        String[] codes = form == null ? null : form.get("code");
        if (codes == null || codes.length != 1 || codes[0] == null ||
            !codes[0].matches("[0-9a-f]{64}")) return badRequest("Invalid code");

        // PostgreSQL UPDATE ... RETURNING makes consumption atomic.
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DB.getConnection();
            ps = conn.prepareStatement(
                "UPDATE analytics_sso_code SET consumed_at = CURRENT_TIMESTAMP " +
                "WHERE code_hash = ? AND consumed_at IS NULL " +
                "AND expires_at > CURRENT_TIMESTAMP " +
                "RETURNING account_id, farm_id");
            ps.setString(1, sha256(codes[0]));
            rs = ps.executeQuery();
            if (!rs.next()) return unauthorized("Invalid or expired code");
            String accountId = rs.getString("account_id");
            BigDecimal farmId = rs.getBigDecimal("farm_id");
            Account currentAccount = Account.getAccount(accountId);
            BigDecimal currentFarmId = AnalyticsFarmAccess.authorizedFarmId(currentAccount);
            if (currentFarmId == null || farmId == null ||
                currentFarmId.compareTo(farmId) != 0) {
                return unauthorized("Account or farm no longer available");
            }
            ObjectNode json = Json.newObject();
            json.put("accountId", accountId);
            json.put("farmId", farmId.toPlainString());
            return ok(json);
        } catch (SQLException ex) {
            play.Logger.error("Analytics SSO exchange failed", ex);
            return internalServerError("Analytics SSO unavailable");
        } finally {
            closeQuietly(rs);
            closeQuietly(ps);
            closeQuietly(conn);
        }
    }

    private static void closeQuietly(AutoCloseable resource) {
        if (resource == null) return;
        try {
            resource.close();
        } catch (Exception ex) {
            play.Logger.error("Analytics SSO JDBC close failed", ex);
        }
    }
}
