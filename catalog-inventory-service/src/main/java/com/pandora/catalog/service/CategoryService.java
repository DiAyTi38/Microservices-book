package com.pandora.catalog.service;

import com.pandora.catalog.domain.entity.Category;
import com.pandora.catalog.dto.request.CreateCategoryRequest;
import com.pandora.catalog.dto.response.CategoryResponse;
import com.pandora.catalog.exception.BusinessException;
import com.pandora.catalog.repository.CategoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class CategoryService {

    private final CategoryRepository categoryRepository;

    @Transactional(readOnly = true)
    public List<CategoryResponse> listCategories() {
        return categoryRepository.findAllByOrderByNameAsc().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public CategoryResponse getCategory(Long id) {
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "CATEGORY_NOT_FOUND",
                        "Category not found with id: " + id
                ));
        return toResponse(category);
    }

    @Transactional
    public CategoryResponse createCategory(CreateCategoryRequest request) {
        String cleanName = request.name().trim();
        String slug = resolveSlug(request.slug(), cleanName);

        if (categoryRepository.existsByNameIgnoreCase(cleanName) || categoryRepository.existsBySlugIgnoreCase(slug)) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "CATEGORY_ALREADY_EXISTS",
                    "Category already exists with name '" + cleanName + "' or slug '" + slug + "'"
            );
        }

        Category category = Category.builder()
                .name(cleanName)
                .slug(slug)
                .ddcPrefix(trimToNull(request.ddcPrefix()))
                .description(trimToNull(request.description()))
                .build();

        return toResponse(categoryRepository.saveAndFlush(category));
    }

    @Transactional
    public CategoryResponse updateCategory(Long id, CreateCategoryRequest request) {
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "CATEGORY_NOT_FOUND",
                        "Category not found with id: " + id
                ));

        String cleanName = request.name().trim();
        String slug = resolveSlug(request.slug(), cleanName);

        if (!category.getName().equalsIgnoreCase(cleanName) && categoryRepository.existsByNameIgnoreCase(cleanName)) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "CATEGORY_ALREADY_EXISTS",
                    "Category already exists with name: " + cleanName
            );
        }
        if (!category.getSlug().equalsIgnoreCase(slug) && categoryRepository.existsBySlugIgnoreCase(slug)) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "CATEGORY_ALREADY_EXISTS",
                    "Category already exists with slug: " + slug
            );
        }

        category.setName(cleanName);
        category.setSlug(slug);
        category.setDdcPrefix(trimToNull(request.ddcPrefix()));
        category.setDescription(trimToNull(request.description()));
        return toResponse(categoryRepository.saveAndFlush(category));
    }

    private CategoryResponse toResponse(Category category) {
        return new CategoryResponse(
                category.getId(),
                category.getName(),
                category.getSlug(),
                category.getDdcPrefix(),
                category.getDescription(),
                category.getCreatedAt(),
                category.getUpdatedAt()
        );
    }

    private String resolveSlug(String requestedSlug, String fallbackName) {
        String source = (requestedSlug != null && !requestedSlug.isBlank()) ? requestedSlug : fallbackName;
        String normalized = Normalizer.normalize(source, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .replace('đ', 'd')
                .replace('Đ', 'D')
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        return normalized.isEmpty() ? "category" : normalized;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
