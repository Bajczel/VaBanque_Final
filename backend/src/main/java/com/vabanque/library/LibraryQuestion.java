package com.vabanque.library;

import com.vabanque.board.StringListJsonConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "library_question")
public class LibraryQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id")
    private LibraryCategory category;

    /** 0-based, easiest first. */
    @Column(nullable = false)
    private int position;

    @Column(nullable = false, length = 500)
    private String prompt;

    @Column(nullable = false, length = 200)
    private String answer;

    @Convert(converter = StringListJsonConverter.class)
    @Column(nullable = false, length = 4000)
    private List<String> alternatives = List.of();

    @Column(name = "media_url", length = 500)
    private String mediaUrl;

    protected LibraryQuestion() {
    }

    public LibraryQuestion(LibraryCategory category, int position, CategoryDocument.Question q) {
        this.category = category;
        this.position = position;
        this.prompt = q.prompt();
        this.answer = q.answer();
        this.alternatives = List.copyOf(q.alternatives());
        this.mediaUrl = q.mediaUrl();
    }

    CategoryDocument.Question toDocument() {
        return new CategoryDocument.Question(prompt, answer, mediaUrl, alternatives);
    }
}
