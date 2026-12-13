package com.vabanque.board;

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
@Table(name = "board_question")
public class BoardQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id")
    private BoardCategory category;

    /** Row in the category, 0-based (easiest first). */
    @Column(nullable = false)
    private int position;

    @Column(name = "points", nullable = false)
    private int value;

    @Column(nullable = false, length = 500)
    private String prompt;

    @Column(nullable = false, length = 200)
    private String answer;

    @Convert(converter = StringListJsonConverter.class)
    @Column(nullable = false, length = 4000)
    private List<String> alternatives = List.of();

    @Column(name = "media_url", length = 500)
    private String mediaUrl;

    protected BoardQuestion() {
    }

    public BoardQuestion(BoardCategory category, int position, int value, String prompt, String answer,
                         List<String> alternatives, String mediaUrl) {
        this.category = category;
        this.position = position;
        this.value = value;
        this.prompt = prompt;
        this.answer = answer;
        this.alternatives = List.copyOf(alternatives);
        this.mediaUrl = mediaUrl;
    }

    public int getValue() {
        return value;
    }

    public String getPrompt() {
        return prompt;
    }

    public String getAnswer() {
        return answer;
    }

    public List<String> getAlternatives() {
        return alternatives;
    }

    public String getMediaUrl() {
        return mediaUrl;
    }
}
