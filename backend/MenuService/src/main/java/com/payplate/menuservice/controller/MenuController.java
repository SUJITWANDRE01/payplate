package com.payplate.menuservice.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.payplate.menuservice.entities.Category;
import com.payplate.menuservice.entities.Menu;
import com.payplate.menuservice.entities.SubCategory;
import com.payplate.menuservice.services.MenuService;

@RestController
@RequestMapping("/Menu")
public class MenuController {

    @Autowired
    MenuService menuService;

    @GetMapping("/getAllCategory")
    public List<Category> getAllCategory() {
        return menuService.getAllCategroy();
    }

    @GetMapping("/getAllSubCategory")
    public List<SubCategory> getAllSubCategory() {
        return menuService.getAllSubCategory();
    }

    @PostMapping("/menu")
    public ResponseEntity<String> saveMenu(
            @RequestParam String menuname,
            @RequestParam String description,
            @RequestParam double price,
            @RequestParam int categoryid,
            @RequestParam int subcategoryid,
            @RequestParam MultipartFile image) {
        try {
            menuService.createMenu(menuname, description, price, categoryid, subcategoryid, image);
            return ResponseEntity.status(HttpStatus.CREATED).body("Menu saved successfully");
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (DataIntegrityViolationException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body("Menu item already exists");
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Failed to save menu");
        }
    }

    @GetMapping("/getAllMenu")
    public List<Menu> getAllMenu() {
        return menuService.getAllMenu();
    }

    @DeleteMapping("/deletemenu/{id}")
    public ResponseEntity<?> deleteMenu(@PathVariable int id) {
        try {
            menuService.deleteMenu(id);
            return ResponseEntity.ok().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(e.getMessage());
        }
    }

    @PutMapping("/updatemenu/{id}")
    public ResponseEntity<?> updateMenu(
            @PathVariable int id,
            @RequestParam String menuname,
            @RequestParam String description,
            @RequestParam double price,
            @RequestParam int categoryid,
            @RequestParam int subcategoryid,
            @RequestParam(required = false) MultipartFile image) {
        try {
            menuService.updateMenu(id, menuname, description, price, categoryid, subcategoryid, image);
            return ResponseEntity.ok("Menu updated successfully");
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (DataIntegrityViolationException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body("Menu item name already exists");
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Update failed");
        }
    }
}
