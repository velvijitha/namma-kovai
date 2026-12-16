package com.nammakovai.storage;

/** A photo that is ready to be stored: the normal size and a small one for cards, both JPEG. */
public record ProcessedImage(byte[] full, byte[] thumbnail) {
}
