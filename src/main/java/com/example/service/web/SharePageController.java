package com.example.service.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class SharePageController {

    @GetMapping({"/share", "/share/{token}"})
    public String sharePage() {
        return "forward:/share-app.html";
    }
}
