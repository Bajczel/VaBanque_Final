package com.vabanque.library;

import com.vabanque.auth.HostPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Category library API ({@link CategoryDocument} JSON). Requires a logged-in host; the library is shared, only the owner may change or delete a category. */
@RestController
@RequestMapping("/api/categories")
public class CategoryLibraryController {

    private final CategoryLibraryService library;

    public CategoryLibraryController(CategoryLibraryService library) {
        this.library = library;
    }

    /** Search by title or description; without {@code q}: the newest categories. */
    @GetMapping
    public List<CategoryLibraryService.CategoryDetails> search(@AuthenticationPrincipal HostPrincipal host,
                                                               @RequestParam(required = false) String q) {
        return library.search(host.id(), q);
    }

    @GetMapping("/{id}")
    public CategoryLibraryService.CategoryDetails get(@AuthenticationPrincipal HostPrincipal host,
                                                      @PathVariable UUID id) {
        return library.get(host.id(), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CategoryLibraryService.CategoryDetails create(@AuthenticationPrincipal HostPrincipal host,
                                                         @RequestBody CategoryDocument category) {
        return library.create(host.id(), category);
    }

    @PutMapping("/{id}")
    public CategoryLibraryService.CategoryDetails update(@AuthenticationPrincipal HostPrincipal host,
                                                         @PathVariable UUID id,
                                                         @RequestBody UpdateCategoryRequest request) {
        return library.update(host.id(), id, request.version(), request.category());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal HostPrincipal host, @PathVariable UUID id) {
        library.delete(host.id(), id);
    }

    public record UpdateCategoryRequest(long version, CategoryDocument category) {
    }
}
