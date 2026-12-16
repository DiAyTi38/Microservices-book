package com.pandora.catalog.service;

import com.pandora.catalog.domain.entity.Author;
import com.pandora.catalog.dto.common.PagedResponse;
import com.pandora.catalog.dto.request.CreateAuthorRequest;
import com.pandora.catalog.dto.response.AuthorResponse;
import com.pandora.catalog.exception.BusinessException;
import com.pandora.catalog.repository.AuthorRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthorService {

    private final AuthorRepository authorRepository;

    @Transactional(readOnly = true)
    public PagedResponse<AuthorResponse> listAuthors(String keyword, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        boolean hasKeyword = keyword != null && !keyword.isBlank();
        String pattern = hasKeyword ? "%" + keyword.trim().toLowerCase() + "%" : "";

        Page<AuthorResponse> result = authorRepository
                .search(hasKeyword, pattern, PageRequest.of(safePage, safeSize))
                .map(this::toResponse);
        return PagedResponse.from(result);
    }

    @Transactional(readOnly = true)
    public AuthorResponse getAuthor(Long id) {
        Author author = authorRepository.findById(id)
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "AUTHOR_NOT_FOUND",
                        "Author not found with id: " + id
                ));
        return toResponse(author);
    }

    @Transactional
    public AuthorResponse createAuthor(CreateAuthorRequest request) {
        String cleanName = request.name().trim();
        if (authorRepository.existsByNameIgnoreCase(cleanName)) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "AUTHOR_ALREADY_EXISTS",
                    "Author already exists with name: " + cleanName
            );
        }

        Author author = Author.builder()
                .name(cleanName)
                .nationality(trimToNull(request.nationality()))
                .biography(trimToNull(request.biography()))
                .build();

        return toResponse(authorRepository.saveAndFlush(author));
    }

    @Transactional
    public AuthorResponse updateAuthor(Long id, CreateAuthorRequest request) {
        Author author = authorRepository.findById(id)
                .orElseThrow(() -> new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "AUTHOR_NOT_FOUND",
                        "Author not found with id: " + id
                ));

        String cleanName = request.name().trim();
        if (!author.getName().equalsIgnoreCase(cleanName) && authorRepository.existsByNameIgnoreCase(cleanName)) {
            throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "AUTHOR_ALREADY_EXISTS",
                    "Author already exists with name: " + cleanName
            );
        }

        author.setName(cleanName);
        author.setNationality(trimToNull(request.nationality()));
        author.setBiography(trimToNull(request.biography()));
        return toResponse(authorRepository.saveAndFlush(author));
    }

    private AuthorResponse toResponse(Author author) {
        return new AuthorResponse(
                author.getId(),
                author.getName(),
                author.getNationality(),
                author.getBiography(),
                author.getCreatedAt(),
                author.getUpdatedAt()
        );
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
