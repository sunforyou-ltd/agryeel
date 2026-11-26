package controllers;

import play.mvc.Controller;
import play.mvc.Result;
import play.mvc.Security;
import compornent.SessionCheckComponent;
import services.AnalyticsSsoService;

/** Thin Play action wrapper; keep database and model operations outside Play action enhancement. */
public class AnalyticsAuthController extends Controller {
    @Security.Authenticated(SessionCheckComponent.class)
    public static Result launch() {
        return AnalyticsSsoService.launch();
    }

    public static Result exchange() {
        return AnalyticsSsoService.exchange();
    }
}
