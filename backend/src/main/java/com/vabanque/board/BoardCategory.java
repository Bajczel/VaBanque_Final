package com.vabanque.board;

import com.vabanque.engine.BoardDocument.RoundType;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import org.hibernate.annotations.BatchSize;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "board_category")
public class BoardCategory {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "board_id")
    private Board board;

    @Enumerated(EnumType.STRING)
    @Column(name = "round_type", nullable = false, length = 10)
    private RoundType roundType;

    /** Column on the board, 0-based, within its round. */
    @Column(nullable = false)
    private int position;

    @Column(nullable = false, length = 80)
    private String title;

    @OneToMany(mappedBy = "category", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position ASC")
    @BatchSize(size = 20)
    private List<BoardQuestion> questions = new ArrayList<>();

    protected BoardCategory() {
    }

    public BoardCategory(Board board, RoundType roundType, int position, String title) {
        this.board = board;
        this.roundType = roundType;
        this.position = position;
        this.title = title;
    }

    public RoundType getRoundType() {
        return roundType;
    }

    public int getPosition() {
        return position;
    }

    public String getTitle() {
        return title;
    }

    public List<BoardQuestion> getQuestions() {
        return questions;
    }
}
