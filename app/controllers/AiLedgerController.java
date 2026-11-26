package controllers;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;

import models.Compartment;
import models.MotochoBase;
import models.MotochoHiryo;
import models.MotochoNouyaku;
import play.libs.Json;
import play.mvc.Controller;
import play.mvc.Result;

import com.avaje.ebean.Ebean;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import compornent.UserComprtnent;

import services.AnalyticsApiAuthService;

/**
 * AI共通コントローラ
 * @author kimura
 *
 */
public class AiLedgerController extends Controller {

  public static Result getLedger(Integer workYear, Double kukakuId) {
    /*-------------------------------------------------------------------*/
    /* アカウント情報の取得
    /*-------------------------------------------------------------------*/
    String accountId = AnalyticsApiAuthService.authenticate(
        "ledger",
        workYear == null ? "" : workYear.toString(),
        kukakuId == null || Double.isNaN(kukakuId) || Double.isInfinite(kukakuId)
            ? "" : java.math.BigDecimal.valueOf(kukakuId).stripTrailingZeros().toPlainString(),
        request().getHeader("X-Analytics-Account-Id"),
        request().getHeader("X-Analytics-Timestamp"),
        request().getHeader("X-Analytics-Nonce"),
        request().getHeader("X-Analytics-Signature"));
    if (accountId == null) {
      return unauthorized("Unauthorized");
    }
    UserComprtnent accountComprtnent = new UserComprtnent();
    int getAccount = accountComprtnent.GetAccountData(accountId);
    if (accountComprtnent.accountData == null ||
        !accountId.equals(accountComprtnent.accountData.accountId) ||
        accountComprtnent.accountData.deleteFlag != 0 ||
        accountComprtnent.accountData.farmId <= 0 ||
        Double.isNaN(accountComprtnent.accountData.farmId) ||
        Double.isInfinite(accountComprtnent.accountData.farmId)) {
      return unauthorized("Unauthorized");
    }
    ObjectNode resultJson = Json.newObject();

    List<Double> kukakuIds = Compartment.getKukakuIdOfFarm(accountComprtnent.accountData.farmId);
    ObjectMapper mapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
    ArrayNode plantings = mapper.createArrayNode();
    SimpleDateFormat sdf = new SimpleDateFormat("yyyyMMdd");

    List<MotochoBase> results = new ArrayList<MotochoBase>();
    results = Ebean.find(MotochoBase.class)
        .select("*")
        .setDistinct(true)
        .where()
        .eq("workYear", workYear.longValue())
        .in("kukakuId", kukakuIds)
        .orderBy("kukakuId")
        .findList();

    for ( MotochoBase base : results ) {
      if ( kukakuId == -1.0 || kukakuId == base.kukakuId ) {
        ObjectNode planting = Json.newObject();
        ObjectNode baseJson = Json.newObject();
        baseJson.put("kukakuId", base.kukakuId);
        baseJson.put("kukakuName", base.kukakuName);
        baseJson.put("kukakuGroupColor", base.kukakuGroupColor);
        baseJson.put("workYear", base.workYear);
        baseJson.put("rotationSpeedOfYear", base.rotationSpeedOfYear);
        baseJson.put("hinsyuId", base.hinsyuId);
        baseJson.put("cropId", base.cropId);
        baseJson.put("hinsyuName", base.hinsyuName);
        baseJson.put("cropName", base.cropName);
        setJsonDate( baseJson, "hashuDate", base.hashuDate);
        baseJson.put("seiikuDayCount", base.seiikuDayCount);
        setJsonDate( baseJson, "finalDisinfectionDate", base.finalDisinfectionDate);
        setJsonDate( baseJson, "finalKansuiDate", base.finalKansuiDate);
        setJsonDate( baseJson, "finalTuihiDate", base.finalTuihiDate);
        setJsonDate( baseJson, "shukakuStartDate", base.shukakuStartDate);
        setJsonDate( baseJson, "shukakuEndDate", base.shukakuEndDate);
        baseJson.put("totalDisinfectionCount", base.totalDisinfectionCount);
        baseJson.put("totalKansuiCount", base.totalKansuiCount);
        baseJson.put("totalTuihiCount", base.totalTuihiCount);
        baseJson.put("totalShukakuCount", base.totalShukakuCount);
        baseJson.put("totalSolarRadiation", base.totalSolarRadiation);
        baseJson.put("totalDisinfectionNumber", base.totalDisinfectionNumber);
        baseJson.put("totalKansuiNumber", base.totalKansuiNumber);
        baseJson.put("totalTuihiNumber", base.totalTuihiNumber);
        baseJson.put("totalShukakuNumber", base.totalShukakuNumber);
        java.sql.Date date = base.workStartDay == null
            ? null
            : new java.sql.Date(base.workStartDay.getTime());
        setJsonDate( baseJson, "workStartDay", date);
        date = base.workEndDay == null
            ? null
            : new java.sql.Date(base.workEndDay.getTime());
        setJsonDate( baseJson, "workEndDay", date);
        baseJson.put("area", base.area);
        baseJson.put("hashuCount", base.hashuCount);
        baseJson.put("nowPredictionPoint", base.nowPredictionPoint);
        baseJson.put("nowPredictionShukaku", base.nowPredictionShukaku);
        setJsonDate( baseJson, "predictionShukakuStartDate", base.predictionShukakuStartDate);
        baseJson.put("predictionShukakuRyo", base.predictionShukakuRyo);
        baseJson.put("naeNo", base.naeNo);
        planting.put("base", baseJson);

        List<MotochoHiryo> motochohiryos = MotochoHiryo.find.where()
                                                .eq("kukakuId", base.kukakuId)
                                                .eq("workYear", base.workYear)
                                                .eq("rotationSpeedOfYear", base.rotationSpeedOfYear)
                                                .findList();
        ArrayNode hiryos = mapper.createArrayNode();
        for ( MotochoHiryo hiryo : motochohiryos) {
          ObjectNode hiryoJson = Json.newObject();
          hiryoJson.put("kukakuId", hiryo.kukakuId);
          hiryoJson.put("workYear", hiryo.workYear);
          hiryoJson.put("rotationSpeedOfYear", hiryo.rotationSpeedOfYear);
          hiryoJson.put("nouhiId", hiryo.nouhiId);
          hiryoJson.put("hiryoNo", hiryo.hiryoNo);
          hiryoJson.put("nouhiName", hiryo.nouhiName);
          hiryoJson.put("nouhiGroupId", hiryo.nouhiGroupId);
          hiryoJson.put("nouhiGroupName", hiryo.nouhiGroupName);
          setJsonDate( hiryoJson, "sanpuDate", hiryo.sanpuDate);
          hiryoJson.put("bairitu", hiryo.bairitu);
          hiryoJson.put("sanpuryo", hiryo.sanpuryo);
          hiryoJson.put("sanpuMethod", hiryo.sanpuMethod);
          hiryoJson.put("yushiSeibun", hiryo.yushiSeibun);
          hiryoJson.put("gUnitValue", hiryo.gUnitValue);
          hiryoJson.put("n", jsonSafe(hiryo.n));
          hiryoJson.put("p", jsonSafe(hiryo.p));
          hiryoJson.put("k", jsonSafe(hiryo.k));
          hiryoJson.put("unit", hiryo.unit);
          hiryoJson.put("mg", jsonSafe(hiryo.mg));
          hiryos.add(hiryoJson);
        }
        planting.put("hiryo", hiryos);

        List<MotochoNouyaku> motochonouyakus = MotochoNouyaku.find.where()
            .eq("kukakuId", base.kukakuId)
            .eq("workYear", base.workYear)
            .eq("rotationSpeedOfYear", base.rotationSpeedOfYear)
            .findList();
        ArrayNode nouyakus = mapper.createArrayNode();
        for ( MotochoNouyaku nouykaku : motochonouyakus) {
        ObjectNode nouyakuJson = Json.newObject();
        nouyakuJson.put("kukakuId", nouykaku.kukakuId);
        nouyakuJson.put("workYear", nouykaku.workYear);
        nouyakuJson.put("rotationSpeedOfYear", nouykaku.rotationSpeedOfYear);
        nouyakuJson.put("nouhiId", nouykaku.nouhiId);
        nouyakuJson.put("hiryoNo", nouykaku.nouyakuNo);
        nouyakuJson.put("nouhiName", nouykaku.nouhiName);
        nouyakuJson.put("nouhiGroupId", nouykaku.nouhiGroupId);
        nouyakuJson.put("nouhiGroupName", nouykaku.nouhiGroupName);
        setJsonDate( nouyakuJson, "sanpuDate", nouykaku.sanpuDate);
        nouyakuJson.put("bairitu", nouykaku.bairitu);
        nouyakuJson.put("sanpuryo", nouykaku.sanpuryo);
        nouyakuJson.put("sanpuMethod", nouykaku.sanpuMethod);
        nouyakuJson.put("yushiSeibun", nouykaku.yushiSeibun);
        nouyakuJson.put("gUnitValue", nouykaku.gUnitValue);
        nouyakuJson.put("n", jsonSafe(nouykaku.n));
        nouyakuJson.put("p", jsonSafe(nouykaku.p));
        nouyakuJson.put("k", jsonSafe(nouykaku.k));
        nouyakuJson.put("unit", nouykaku.unit);
        nouyakus.add(nouyakuJson);
        }
        planting.put("nouyaku", nouyakus);




        plantings.add(planting);
      }
    }

    resultJson.put("workYear", workYear.intValue());
    resultJson.put("plantings", plantings);
    return ok(resultJson);
  }
  public static Result getOptions(Integer workYear) {

    /*-------------------------------------------------------------------*/
    /* アカウント情報の取得
    /*-------------------------------------------------------------------*/
    String accountId = AnalyticsApiAuthService.authenticate(
        "options",
        workYear == null ? "" : workYear.toString(),
        "",
        request().getHeader("X-Analytics-Account-Id"),
        request().getHeader("X-Analytics-Timestamp"),
        request().getHeader("X-Analytics-Nonce"),
        request().getHeader("X-Analytics-Signature"));
    if (accountId == null) {
      return unauthorized("Unauthorized");
    }
    UserComprtnent accountComprtnent = new UserComprtnent();
    int getAccount = accountComprtnent.GetAccountData(accountId);
    if (accountComprtnent.accountData == null ||
        !accountId.equals(accountComprtnent.accountData.accountId) ||
        accountComprtnent.accountData.deleteFlag != 0 ||
        accountComprtnent.accountData.farmId <= 0 ||
        Double.isNaN(accountComprtnent.accountData.farmId) ||
        Double.isInfinite(accountComprtnent.accountData.farmId)) {
      return unauthorized("Unauthorized");
    }

    ObjectNode resultJson = Json.newObject();
    ObjectMapper mapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
    ArrayNode years = mapper.createArrayNode();
    ArrayNode kukakus = mapper.createArrayNode();

    List<Double> kukakuIds = Compartment.getKukakuIdOfFarm(accountComprtnent.accountData.farmId);
    List<MotochoBase> results = new ArrayList<MotochoBase>();


    if (kukakuIds.isEmpty()) {
      return ok(resultJson);
    }

    // 区画IDと作業年だけを重複なしで取得
    results = Ebean.find(MotochoBase.class)
            .select("kukakuId, workYear")
            .setDistinct(true)
            .where()
            .in("kukakuId", kukakuIds)
            .orderBy("workYear desc, kukakuId")
            .findList();

    int oldYear = 0;
    int defYear = 0;
    boolean isFirst = true;
    if ( workYear != null ) {
      isFirst = false;
    }

    for ( MotochoBase base : results ) {
      if ( oldYear != base.workYear ) {
        years.add(base.workYear);
        if ( oldYear != 0 ) {
          isFirst = false;
        }
        else {
          defYear = base.workYear;
        }
      }
      if ( isFirst ) {
        ObjectNode kukaku = Json.newObject();
        kukaku.put("kukakuId", base.kukakuId);
        Compartment cp = Compartment.getCompartmentInfo(base.kukakuId);
        kukaku.put("kukakuName", cp.kukakuName);
        kukakus.add(kukaku);
      }
      else {
        if (workYear != null && workYear.intValue() == base.workYear ) {
          ObjectNode kukaku = Json.newObject();
          kukaku.put("kukakuId", base.kukakuId);
          Compartment cp = Compartment.getCompartmentInfo(base.kukakuId);
          kukaku.put("kukakuName", cp.kukakuName);
          kukakus.add(kukaku);
        }
      }
      oldYear = base.workYear;
    }

    resultJson.put("workYears", years);
    resultJson.put("defaultWorkYear", defYear);
    resultJson.put("kukakus", kukakus);
    if ( workYear != null ) {
      resultJson.put("workYear", workYear.intValue());
    }
    else {
      resultJson.put("workYear", defYear);
    }


    return ok(resultJson);
  }
  private static void setJsonDate(ObjectNode json, String key, java.sql.Date date) {
    SimpleDateFormat sdf = new SimpleDateFormat("yyyyMMdd");
    if ( date == null ) {
      json.put( key, "");
    }
    else {
      json.put( key, sdf.format(date));
    }
  }
  private static Double jsonSafe(Double value) {
    if (value == null) {
        return null;
    }

    return Double.isNaN(value) || Double.isInfinite(value)
        ? null
        : value;
  }
}
