package com.ookasamoti.iroha.colorpalette.client;

import com.ookasamoti.iroha.colorpalette.palette.HighlightMarker;

import java.util.List;

/**
 * サーバーから同期された現在のハイライトマーカー一覧を保持する。
 */
public final class ClientHighlightState {
	private static List<HighlightMarker> markers = List.of();

	private ClientHighlightState() {
	}

	public static void set(List<HighlightMarker> newMarkers) {
		markers = newMarkers;
	}

	public static List<HighlightMarker> get() {
		return markers;
	}
}
