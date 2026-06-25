package smartroute.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/**
 * A custom index-mapped Binary Min-Heap priority queue.
 * Provides O(log N) insertion, extraction, and decrease-key operations.
 */
public class MinHeap<T> {
    private static class HeapNode<T> {
        T value;
        double priority;

        HeapNode(T value, double priority) {
            this.value = value;
            this.priority = priority;
        }
    }

    private final ArrayList<HeapNode<T>> heap;
    private final Map<T, Integer> indexMap; // Maps element value to its index in the heap array

    public MinHeap() {
        this.heap = new ArrayList<>();
        this.indexMap = new HashMap<>();
    }

    public int size() {
        return heap.size();
    }

    public boolean isEmpty() {
        return heap.isEmpty();
    }

    public void insert(T value, double priority) {
        if (indexMap.containsKey(value)) {
            decreaseKey(value, priority);
            return;
        }
        HeapNode<T> node = new HeapNode<>(value, priority);
        heap.add(node);
        int currentIndex = heap.size() - 1;
        indexMap.put(value, currentIndex);
        heapifyUp(currentIndex);
    }

    public T extractMin() {
        if (isEmpty()) {
            return null;
        }
        T minVal = heap.get(0).value;
        indexMap.remove(minVal);
        
        if (heap.size() == 1) {
            heap.remove(0);
        } else {
            HeapNode<T> lastNode = heap.remove(heap.size() - 1);
            heap.set(0, lastNode);
            indexMap.put(lastNode.value, 0);
            heapifyDown(0);
        }
        return minVal;
    }

    public double getPriority(T value) {
        Integer idx = indexMap.get(value);
        if (idx == null) return Double.POSITIVE_INFINITY;
        return heap.get(idx).priority;
    }

    public void decreaseKey(T value, double newPriority) {
        Integer idx = indexMap.get(value);
        if (idx == null) {
            insert(value, newPriority);
            return;
        }
        if (newPriority >= heap.get(idx).priority) {
            return; // Heap is min-heap, only allow decreasing key
        }
        heap.get(idx).priority = newPriority;
        heapifyUp(idx);
    }

    public boolean contains(T value) {
        return indexMap.containsKey(value);
    }

    private void heapifyUp(int i) {
        while (i > 0) {
            int parent = (i - 1) / 2;
            if (heap.get(i).priority < heap.get(parent).priority) {
                swap(i, parent);
                i = parent;
            } else {
                break;
            }
        }
    }

    private void heapifyDown(int i) {
        int size = heap.size();
        while (true) {
            int left = 2 * i + 1;
            int right = 2 * i + 2;
            int smallest = i;

            if (left < size && heap.get(left).priority < heap.get(smallest).priority) {
                smallest = left;
            }
            if (right < size && heap.get(right).priority < heap.get(smallest).priority) {
                smallest = right;
            }

            if (smallest != i) {
                swap(i, smallest);
                i = smallest;
            } else {
                break;
            }
        }
    }

    private void swap(int i, int j) {
        HeapNode<T> temp = heap.get(i);
        heap.set(i, heap.get(j));
        heap.set(j, temp);
        indexMap.put(heap.get(i).value, i);
        indexMap.put(heap.get(j).value, j);
    }
}
