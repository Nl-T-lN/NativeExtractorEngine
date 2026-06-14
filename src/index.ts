import { requireNativeModule } from 'expo-modules-core';

// Helper to safely get the native module
function getNativeModule() {
  try {
    return requireNativeModule('KaineticExtractor');
  } catch (e) {
    console.error('KaineticExtractor: Native module not found. Ensure you have rebuilt the native app.');
    return null;
  }
}

const KaineticExtractor = getNativeModule();

export interface StreamResult {
  url: string;
  mimeType: string;
  bitrate: number;
}

export default {
  async getAudioStreamUrl(videoId: string): Promise<StreamResult> {
    if (!KaineticExtractor) {
      throw new Error('KaineticExtractor native module is not available.');
    }
    return await KaineticExtractor.getAudioStreamUrl(videoId);
  }
};
