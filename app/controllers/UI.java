package controllers;

import java.io.File;

import play.libs.Json;
import play.mvc.Controller;
import play.mvc.Result;

import com.fasterxml.jackson.databind.node.ObjectNode;

public class UI extends Controller {

    /**
     * 【AGRYEEL】UIテスト画面遷移
     * @return UI画面レンダー
     */
    public static Result move() {
        return ok(views.html.ui.render());
    }
    public static Result sslserverfile() {
        File file = new File("C:\\agryeel\\public\\.well-known\\pki-validation\\dd1b6cad089f5c4f9aeedbcc1ac72b2a.txt");
        return ok(file);
    }
}
