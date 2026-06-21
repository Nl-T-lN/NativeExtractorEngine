# kainetic-extractor

A high-performance, native React Native/Expo module for robust YouTube audio stream extraction. 

Powered by [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) engine on the native layer, `kainetic-extractor` completely bypasses the limitations of JavaScript-based scraping libraries (like `ytdl-core`) which frequently fail on mobile environments due to complex signature deciphering and PoToken bot protections.

## Features

- **Native Execution**: Runs entirely in Kotlin/C++ natively, avoiding the JS bridge bottleneck for heavy decryption tasks.
- **Bot-Protection Resilience**: Automatically handles YouTube's Proof of Origin (PoToken) and signature deciphering.
- **Expo Native Modules**: Built using the modern Expo Modules API for seamless auto-linking in both bare and managed Expo workflows.
- **Adaptive Stream Filtering**: Automatically identifies and extracts the highest quality pure-audio streams (M4A/Opus) without downloading heavy video manifests.

## Installation

Since this is a native module, it requires a custom development build (it will not work in Expo Go).

```bash
# Using npm
npm install kainetic-extractor

# Using yarn
yarn add kainetic-extractor

# Using expo
npx expo install kainetic-extractor
```

After installation, if you are using bare React Native, do not forget to run pod install:
```bash
npx pod-install
```

If you are using Expo, simply rebuild your development client:
```bash
npx expo run:android
# or
npx expo run:ios
```

## Usage

The module is extremely straightforward to use. It exports a default object containing asynchronous methods to interface with the native extractor engine.

```typescript
import KaineticExtractor from 'kainetic-extractor';
import type { StreamResult } from 'kainetic-extractor';

async function playAudio(videoId: string) {
  try {
    // Pass any valid YouTube Video ID
    const stream: StreamResult = await KaineticExtractor.getAudioStreamUrl(videoId);
    
    console.log("Direct Stream URL:", stream.url);
    console.log("Mime Type:", stream.mimeType);
    console.log("Bitrate:", stream.bitrate);

    // You can now pass stream.url directly to expo-av, react-native-track-player, etc.
    // await TrackPlayer.add({ url: stream.url, ... });

  } catch (error) {
    console.error("Failed to extract audio stream:", error);
  }
}
```

## API Reference

### `getAudioStreamUrl(videoId: string): Promise<StreamResult>`

Extracts the highest available audio-only stream for a given YouTube video.

**Parameters:**
- `videoId` (`string`): The 11-character YouTube video identifier (e.g., `dQw4w9WgXcQ`).

**Returns:**
A `Promise` resolving to a `StreamResult` object containing the metadata required to begin playback.

### `StreamResult`

```typescript
interface StreamResult {
  /**
   * The direct, deciphered URL to the raw audio file. 
   * This URL can be passed directly to native media players.
   */
  url: string;

  /**
   * The MIME type of the audio stream (e.g., 'audio/mp4', 'audio/webm').
   */
  mimeType: string;

  /**
   * The bitrate of the stream in bits per second (e.g., 128000 for 128kbps).
   */
  bitrate: number;
}
```

## Why `kainetic-extractor`?

Building custom streaming applications in React Native is notoriously difficult due to YouTube's constantly evolving bot protections. Standard JavaScript implementations rely on web-scraping regexes that break frequently and perform poorly on mobile CPUs. 

By wrapping `NewPipeExtractor`, we delegate the complex parsing and signature deciphering to a community-maintained, native Java library that is highly resilient to API changes, ensuring your streams start instantly and reliably.

## Credits & Acknowledgements

This module is built upon the incredible work of the open-source community:

- **[NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor)**: The core extraction engine. `kainetic-extractor` does not scrape YouTube itself; rather, it securely bridges your React Native environment to NewPipe's battle-tested Android Gradle library (`com.github.TeamNewPipe:NewPipeExtractor`), which handles the heavy lifting of deciphering signatures and bypassing PoToken constraints natively.
- **[Metrolist](https://github.com/metrolist/metrolist)**: The architectural inspiration for this bridge. The asynchronous Coroutine logic and Android streaming initialization patterns implemented in our Expo Module were heavily inspired by and ported from the exceptional Kotlin codebase of the Metrolist music player.

## License

MIT

