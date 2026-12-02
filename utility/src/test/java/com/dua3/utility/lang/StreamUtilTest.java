package com.dua3.utility.lang;

import com.dua3.utility.data.Pair;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

class StreamUtilTest {

    @Test
    void zipStreamsOfEqualLength() {
        // concatenate two streams
        List<Pair<Integer, Integer>> actual = StreamUtil.zip(
                Stream.of(1, 3, 5),
                Stream.of(2, 4, 6),
                Pair::of
        ).toList();

        List<Pair<Integer, Integer>> expected = List.of(
                Pair.of(1, 2),
                Pair.of(3, 4),
                Pair.of(5, 6)
        );

        Assertions.assertIterableEquals(expected, actual);
    }

    @Test
    void zipStreamsOfDifferentLength() {
        // concatenate two streams
        List<Pair<Integer, Integer>> actual = StreamUtil.zip(
                Stream.of(1, 3, 5),
                Stream.of(2, 4),
                Pair::of
        ).toList();

        List<Pair<Integer, Integer>> expected = List.of(
                Pair.of(1, 2),
                Pair.of(3, 4)
        );

        Assertions.assertIterableEquals(expected, actual);
    }

    @Test
    void concatTwoStreams() {
        List<Integer> actual = StreamUtil.concat(
                Stream.of(1, 3, 5),
                Stream.of(2, 4)
        ).toList();

        List<Integer> expected = List.of(1, 3, 5, 2, 4);

        Assertions.assertIterableEquals(expected, actual);
    }

    @Test
    void concatEmptyStreams() {
        List<Integer> actual = StreamUtil.concat(
                Stream.<Integer>of(),
                Stream.<Integer>of()
        ).toList();

        List<Integer> expected = List.of();

        Assertions.assertIterableEquals(expected, actual);
    }

    @Test
    void concatEmptyAndNonEmptyStream() {
        List<Integer> actual = StreamUtil.concat(
                Stream.<Integer>of(),
                Stream.of(1, 3, 5)
        ).toList();

        List<Integer> expected = List.of(1, 3, 5);

        Assertions.assertIterableEquals(expected, actual);
    }

    @Test
    void concatStreamsOrderVerification() {
        List<Integer> actual = StreamUtil.concat(
                Stream.of(1, 2),
                Stream.of(3, 4),
                Stream.of(5, 6)
        ).parallel().toList();

        List<Integer> expected = List.of(1, 2, 3, 4, 5, 6);

        Assertions.assertIterableEquals(expected, actual);
    }

    @Test
    void concatSingleStream() {
        List<Integer> actual = StreamUtil.concat(
                Stream.of(1, 3, 5)
        ).toList();

        List<Integer> expected = List.of(1, 3, 5);

        Assertions.assertIterableEquals(expected, actual);
    }

    @Test
    void concatNoArgs() {
        List<Integer> actual = StreamUtil.<Integer>concat().toList();

        List<Integer> expected = List.of();

        Assertions.assertIterableEquals(expected, actual);
    }

    @Test
    void concatThreeStreams() {
        List<Integer> actual = StreamUtil.concat(
                Stream.of(1, 3, 5),
                Stream.of(2, 4),
                Stream.of(7, 8, 9)
        ).toList();

        List<Integer> expected = List.of(1, 3, 5, 2, 4, 7, 8, 9);

        Assertions.assertIterableEquals(expected, actual);
    }

    @Test
    void concatClosesInputsOnlyWhenResultCloses() {
        List<Integer> closed = new ArrayList<>();
        var closeFailure = new IllegalStateException("close failed");
        var first = Stream.of(1).onClose(() -> {
            closed.add(1);
            throw closeFailure;
        });
        var second = Stream.of(2).onClose(() -> closed.add(2));
        var concatenated = StreamUtil.concat(first, second);

        Assertions.assertEquals(List.of(1, 2), concatenated.toList());
        Assertions.assertTrue(closed.isEmpty());
        Assertions.assertSame(closeFailure, Assertions.assertThrows(IllegalStateException.class, concatenated::close));
        Assertions.assertEquals(List.of(1, 2), closed);
    }

    @Test
    void concatIteratorReadsOneElementAndClosesUnvisitedInputs() {
        List<Integer> read = new ArrayList<>();
        List<Integer> closed = new ArrayList<>();
        try (var concatenated = StreamUtil.concat(
                Stream.of(1, 2).peek(read::add).onClose(() -> closed.add(1)),
                Stream.of(3).peek(read::add).onClose(() -> closed.add(2)))) {
            Assertions.assertEquals(1, concatenated.iterator().next());
            Assertions.assertEquals(List.of(1), read);
            Assertions.assertTrue(closed.isEmpty());
        }
        Assertions.assertEquals(List.of(1, 2), closed);
    }

    @Test
    void merge() {
        List<Integer> actual = StreamUtil.merge(
                Stream.of(1, 3, 5, 8),
                Stream.of(7, 9),
                Stream.of(2, 4, 6)
        ).toList();

        List<Integer> expected = List.of(1, 2, 3, 4, 5, 6, 7, 8, 9);

        Assertions.assertIterableEquals(expected, actual);
    }

    @Test
    void mergeDoesNotCompareUntilTraversed() {
        Comparator<Integer> comparator = (first, second) -> {
            throw new AssertionError("Unexpected comparison");
        };
        try (var merged = StreamUtil.merge(comparator, Stream.of(2), Stream.of(1))) {
            Assertions.assertEquals(0, merged.limit(0).count());
        }
    }

    @Test
    void mergeClosesInputsAfterComparatorFailure() {
        List<Integer> closed = new ArrayList<>();
        var comparisonFailure = new IllegalStateException("comparison failed");
        Comparator<Integer> comparator = (first, second) -> {
            throw comparisonFailure;
        };

        var failure = Assertions.assertThrows(IllegalStateException.class, () -> {
            try (var merged = StreamUtil.merge(comparator,
                    Stream.of(2).onClose(() -> closed.add(2)),
                    Stream.of(1).onClose(() -> closed.add(1)))) {
                merged.findFirst();
            }
        });
        Assertions.assertSame(comparisonFailure, failure);
        Assertions.assertEquals(List.of(2, 1), closed);
    }

    @Test
    void mergeKeepsInputOrderForEqualElements() {
        try (var merged = StreamUtil.merge((first, second) -> 0,
                Stream.of(1, 2), Stream.empty(), Stream.of(3, 4))) {
            Assertions.assertEquals(List.of(1, 2, 3, 4), merged.toList());
        }
    }
}
