package com.payplate.menuservice;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import com.payplate.menuservice.entities.Category;
import com.payplate.menuservice.entities.Menu;
import com.payplate.menuservice.entities.SubCategory;
import com.payplate.menuservice.repositories.CategoryRepository;
import com.payplate.menuservice.repositories.MenuRepository;
import com.payplate.menuservice.repositories.SubCategoryRepository;
import com.payplate.menuservice.services.MenuService;

@ExtendWith(MockitoExtension.class)
class MenuServiceUploadTest {

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private SubCategoryRepository subCategoryRepository;

    @Mock
    private MenuRepository menuRepository;

    @InjectMocks
    private MenuService menuService;

    @TempDir
    Path tempDir;

    @Test
    void createMenuSanitizesFilenameAndStoresInUploadDir() throws Exception {
        ReflectionTestUtils.setField(menuService, "uploadDir", tempDir.toString());

        Category cat = new Category();
        cat.setCategoryid(1);
        SubCategory sub = new SubCategory();
        sub.setSubcategoryid(1);

        when(categoryRepository.findById(1)).thenReturn(Optional.of(cat));
        when(subCategoryRepository.findById(1)).thenReturn(Optional.of(sub));
        when(menuRepository.save(any(Menu.class))).thenAnswer(inv -> inv.getArgument(0));

        MockMultipartFile file = new MockMultipartFile(
                "image",
                "../../evil path/Paneer Tikka.png",
                "image/png",
                new byte[] {1, 2, 3});

        Menu saved = menuService.createMenu("Paneer Tikka", "Grilled paneer", 250.0, 1, 1, file);

        assertTrue(saved.getImageUrl().startsWith("/images/menu/"));
        assertFalse(saved.getImageUrl().contains(".."));
        assertEquals(1L, Files.list(tempDir).count());
    }

    @Test
    void createMenuRejectsUnsupportedExtension() {
        ReflectionTestUtils.setField(menuService, "uploadDir", tempDir.toString());

        Category cat = new Category();
        SubCategory sub = new SubCategory();
        when(categoryRepository.findById(1)).thenReturn(Optional.of(cat));
        when(subCategoryRepository.findById(1)).thenReturn(Optional.of(sub));

        MockMultipartFile badFile = new MockMultipartFile(
                "image",
                "script.sh",
                "text/plain",
                "echo hi".getBytes());

        assertThrows(IllegalArgumentException.class,
                () -> menuService.createMenu("Bad Dish", "desc", 100.0, 1, 1, badFile));
    }
}
