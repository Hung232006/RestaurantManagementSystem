package com.example.restaurantmanagementsystem.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class KitchenController {

    @GetMapping({"/", "/index.html"})
    public String overview() {
        return "index";
    }

    @GetMapping("/dishes.html")
    public String dishes() {
        return "dishes";
    }

    @GetMapping("/chefs.html")
    public String chefs() {
        return "chefs";
    }

    @GetMapping("/queue.html")
    public String queue() {
        return "queue";
    }

    @GetMapping("/logs.html")
    public String logs() {
        return "logs";
    }

    @GetMapping("/analytics.html")
    public String analytics() {
        return "analytics";
    }
}
