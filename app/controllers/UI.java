package controllers;

import java.io.File;

import play.mvc.Controller;
import play.mvc.Result;

public class UI extends Controller {

    /**
     * 【AGRYEEL】UIテスト画面遷移
     * @return UI画面レンダー
     */
    public static Result move() {
        return ok(views.html.ui.render());
    }
    public static Result sslserverfile() {
        File file = new File("C:\\agryeel\\public\\.well-known\\pki-validation\\04474047e02621359f90bac99bccbd6f.txt");
        return ok(file);
    }
}
