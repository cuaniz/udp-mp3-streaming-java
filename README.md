# UDP MP3 Streaming with Metadata

A Java client-server application that transfers MP3 files over UDP using numbered packets, timeout-based retransmission, metadata extraction, and local playback.

## Quick path

1. Add your own `.mp3` files to:

   ```text
   canciones/
   ```

2. Start the server:

   ```bash
   mvn compile exec:java -Dexec.mainClass=com.mycompany.practica3udp.Servidor
   ```

3. Start the client in another terminal:

   ```bash
   mvn compile exec:java -Dexec.mainClass=com.mycompany.practica3udp.Cliente
   ```

4. Select a song from the catalog.

## What this demonstrates

| Area | Implementation |
|------|----------------|
| UDP networking | `DatagramSocket`, `DatagramPacket` |
| Reliability over UDP | Sequence numbers, packet tracking, timeout retries, retransmission requests |
| Media metadata | `jaudiotagger` for artist, album, bitrate, and duration |
| Playback | `JLayer` player and stream-based playback |

## Why it matters

UDP does not guarantee delivery or ordering. This project explores how an application can add basic reliability mechanisms on top of UDP while still working with binary media data.

## Repository note

MP3 files are intentionally not committed. Add local test files under `canciones/` when running the project.

## Limitations

- The server stores the currently requested file in global state, so concurrent clients requesting different songs can conflict.
- Packet size and timeout values are fixed in code.
- This is an academic exploration of UDP reliability patterns, not a production streaming server.
