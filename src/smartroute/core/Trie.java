package smartroute.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A custom prefix tree (Trie) for location search autocomplete.
 */
public class Trie {
    private static class TrieNode {
        Map<Character, TrieNode> children = new HashMap<>();
        boolean isEndOfWord = false;
        String word = null;
    }

    private final TrieNode root;

    public Trie() {
        this.root = new TrieNode();
    }

    /**
     * Inserts a location name into the Trie.
     */
    public void insert(String word) {
        if (word == null || word.trim().isEmpty()) return;
        TrieNode current = root;
        String lowerWord = word.toLowerCase();
        for (int i = 0; i < lowerWord.length(); i++) {
            char ch = lowerWord.charAt(i);
            current.children.putIfAbsent(ch, new TrieNode());
            current = current.children.get(ch);
        }
        current.isEndOfWord = true;
        current.word = word; // Save the original word with correct casing
    }

    /**
     * Removes a location name from the Trie.
     */
    public void remove(String word) {
        if (word == null) return;
        delete(root, word.toLowerCase(), 0);
    }

    private boolean delete(TrieNode current, String word, int index) {
        if (index == word.length()) {
            if (!current.isEndOfWord) {
                return false;
            }
            current.isEndOfWord = false;
            current.word = null;
            return current.children.isEmpty();
        }
        char ch = word.charAt(index);
        TrieNode node = current.children.get(ch);
        if (node == null) {
            return false;
        }
        boolean shouldDeleteCurrentNode = delete(node, word, index + 1);

        if (shouldDeleteCurrentNode) {
            current.children.remove(ch);
            return current.children.isEmpty() && !current.isEndOfWord;
        }
        return false;
    }

    /**
     * Returns a list of words that start with the given prefix.
     */
    public List<String> autocomplete(String prefix) {
        List<String> results = new ArrayList<>();
        if (prefix == null) return results;
        TrieNode current = root;
        String lowerPrefix = prefix.trim().toLowerCase();
        for (int i = 0; i < lowerPrefix.length(); i++) {
            char ch = lowerPrefix.charAt(i);
            current = current.children.get(ch);
            if (current == null) {
                return results; // Prefix prefix does not exist
            }
        }
        findAllWords(current, results);
        return results;
    }

    private void findAllWords(TrieNode node, List<String> results) {
        if (node.isEndOfWord && node.word != null) {
            results.add(node.word);
        }
        for (TrieNode child : node.children.values()) {
            findAllWords(child, results);
        }
    }
}
