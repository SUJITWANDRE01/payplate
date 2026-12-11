package com.payplate.menuservice.services;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.payplate.menuservice.entities.Category;
import com.payplate.menuservice.entities.Menu;
import com.payplate.menuservice.entities.SubCategory;
import com.payplate.menuservice.repositories.CategoryRepository;
import com.payplate.menuservice.repositories.MenuRepository;
import com.payplate.menuservice.repositories.SubCategoryRepository;

import jakarta.transaction.Transactional;

@Service
@Transactional
public class MenuService {

    private static final String IMAGE_URL_PREFIX = "/images/menu/";
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(".png", ".jpg", ".jpeg", ".webp", ".gif");

    @Value("${app.upload.dir:uploads/menu}")
    private String uploadDir;

    @Autowired
    SubCategoryRepository subCategoryRepository;

    @Autowired
    CategoryRepository categoryRepository;

    @Autowired
    MenuRepository menuRepository;

    public List<Category> getAllCategroy() {
        return categoryRepository.findAll();
    }

    public List<SubCategory> getAllSubCategory() {
        return subCategoryRepository.findAll();
    }

    public Category getByCatId(int id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Category not found"));
    }

    public SubCategory getBySubCatId(int id) {
        return subCategoryRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("SubCategory not found"));
    }

    public Menu createMenu(
            String menuname,
            String description,
            double price,
            int categoryid,
            int subcategoryid,
            MultipartFile image) throws IOException {
        validateMenuFields(menuname, price);
        if (image == null || image.isEmpty()) {
            throw new IllegalArgumentException("Menu image is required");
        }

        Category category = getByCatId(categoryid);
        SubCategory subCategory = getBySubCatId(subcategoryid);
        String savedFileName = storeImage(image);

        Menu menu = new Menu();
        menu.setMenuname(menuname.trim());
        menu.setDescription(description != null ? description.trim() : "");
        menu.setPrice(price);
        menu.setCategory(category);
        menu.setSubCategory(subCategory);
        menu.setImageUrl(IMAGE_URL_PREFIX + savedFileName);

        return menuRepository.save(menu);
    }

    public void save(Menu menu) {
        menuRepository.save(menu);
    }

    public List<Menu> getAllMenu() {
        return menuRepository.findAll();
    }

    public void deleteMenu(int id) {
        Menu menu = menuRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Menu not found"));

        deleteImageIfPresent(menu.getImageUrl());
        menuRepository.deleteById(id);
    }

    public void updateMenu(int id, String name, String desc, double price,
            int catId, int subId, MultipartFile image) throws IOException {
        validateMenuFields(name, price);

        Menu menu = menuRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Menu not found"));

        menu.setMenuname(name.trim());
        menu.setDescription(desc != null ? desc.trim() : "");
        menu.setPrice(price);
        menu.setCategory(getByCatId(catId));
        menu.setSubCategory(getBySubCatId(subId));

        if (image != null && !image.isEmpty()) {
            String newFileName = storeImage(image);
            deleteImageIfPresent(menu.getImageUrl());
            menu.setImageUrl(IMAGE_URL_PREFIX + newFileName);
        }

        menuRepository.save(menu);
    }

    private void validateMenuFields(String name, double price) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Menu name is required");
        }
        if (price <= 0) {
            throw new IllegalArgumentException("Price must be greater than zero");
        }
    }

    private String storeImage(MultipartFile image) throws IOException {
        String original = image.getOriginalFilename();
        String baseName = original != null ? Paths.get(original).getFileName().toString() : "image.png";
        String sanitized = baseName.replaceAll("[^a-zA-Z0-9._-]", "_");

        int dotIdx = sanitized.lastIndexOf('.');
        String ext = dotIdx >= 0 ? sanitized.substring(dotIdx).toLowerCase(Locale.ROOT) : "";
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw new IllegalArgumentException("Unsupported image format. Allowed: png, jpg, jpeg, webp, gif");
        }

        Path uploadRoot = Paths.get(uploadDir).toAbsolutePath().normalize();
        Files.createDirectories(uploadRoot);

        String fileName = System.currentTimeMillis() + "_" + UUID.randomUUID().toString().substring(0, 8) + "_" + sanitized;
        Path targetPath = uploadRoot.resolve(fileName).normalize();
        if (!targetPath.startsWith(uploadRoot)) {
            throw new IllegalArgumentException("Invalid image filename");
        }

        Files.write(targetPath, image.getBytes());
        return fileName;
    }

    private void deleteImageIfPresent(String imageUrl) {
        if (imageUrl == null || !imageUrl.startsWith(IMAGE_URL_PREFIX)) {
            return;
        }
        String fileName = Paths.get(imageUrl.substring(IMAGE_URL_PREFIX.length())).getFileName().toString();
        Path uploadRoot = Paths.get(uploadDir).toAbsolutePath().normalize();
        Path targetPath = uploadRoot.resolve(fileName).normalize();
        if (!targetPath.startsWith(uploadRoot)) {
            return;
        }
        try {
            Files.deleteIfExists(targetPath);
        } catch (IOException e) {
            throw new RuntimeException("Failed to delete image file: " + targetPath, e);
        }
    }
}
