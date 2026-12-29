package com.casino.game.service;

import java.util.List;

import com.casino.game.model.Card;

/** Shuffles the shoe of a new blackjack round. Tests replace it to fix the cards. */
public interface CardShuffler {

    /** All cards of a new shoe ({@code BlackjackRound.DECKS} decks) in random order. */
    List<Card> shuffledShoe();
}
