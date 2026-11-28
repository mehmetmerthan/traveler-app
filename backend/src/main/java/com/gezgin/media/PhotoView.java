package com.gezgin.media;

import java.util.UUID;

/**
 * The {@code Photo} GraphQL type: an uploaded image as the client displays it. The URLs are opaque to the
 * client (API_CONTRACT section 8).
 *
 * @param id media id
 * @param url URL of the display version
 * @param thumbnailUrl URL of the thumbnail
 * @param width width of the display version
 * @param height height of the display version
 */
public record PhotoView(UUID id, String url, String thumbnailUrl, int width, int height) {}
