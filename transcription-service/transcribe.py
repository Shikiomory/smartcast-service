
#!/usr/bin/env python3

import argparse
import json
import sys
from pathlib import Path
from functools import lru_cache

from faster_whisper import WhisperModel


SUPPORTED_EXTENSIONS = {".mp3", ".wav", ".m4a", ".aac", ".ogg", ".flac"}


@lru_cache(maxsize=1)
def load_model(model_size: str, device: str,
               compute_type: str) -> WhisperModel:
    return WhisperModel(
        model_size,
        device=device,
        compute_type=compute_type,
    )


def transcribe(audio_path: Path, model_size: str, language: str | None,
               device: str, compute_type: str) -> dict:
    model = load_model(model_size, device, compute_type)

    segments, info = model.transcribe(
        str(audio_path),
        language=language,
        beam_size=5,
        word_timestamps=True,
        vad_filter=True,
    )

    result_segments = []
    result_words = []
    text_parts = []

    for segment in segments:
        segment_text = segment.text.strip()
        text_parts.append(segment_text)

        words = []
        if segment.words:
            for word in segment.words:
                item = {
                    "word": word.word.strip(),
                    "start": round(float(word.start), 3),
                    "end": round(float(word.end), 3),
                    "probability": (
                        round(float(word.probability), 4)
                        if word.probability is not None else None
                    ),
                }
                words.append(item)
                result_words.append(item)

        result_segments.append({
            "start": round(float(segment.start), 3),
            "end": round(float(segment.end), 3),
            "text": segment_text,
            "words": words,
        })

    return {
        "language": info.language,
        "language_probability": round(float(info.language_probability), 4),
        "duration": round(float(info.duration), 3),
        "full_text": " ".join(part for part in text_parts if part),
        "segments": result_segments,
        "words": result_words,
    }


def main() -> int:
    parser = argparse.ArgumentParser(
        description="Audio transcription using Faster-Whisper"
    )
    parser.add_argument("audio", type=Path, help="Path to an audio file")
    parser.add_argument(
        "--model", default="small",
        choices=["tiny", "base", "small", "medium", "large-v3"],
        help="Whisper model size (default: small)",
    )
    parser.add_argument(
        "--language", default=None,
        help="Audio language, e.g. ru or en. Omit for auto-detection.",
    )
    parser.add_argument(
        "--device", default="cpu", choices=["cpu", "cuda"],
        help="Inference device. CPU is the safe default.",
    )
    parser.add_argument(
        "--compute-type", default=None,
        help="For example int8 (CPU) or float16 (CUDA). Defaults by device.",
    )
    parser.add_argument(
        "--output", type=Path, default=None,
        help="Output JSON path. By default uses the audio filename with .json.",
    )
    args = parser.parse_args()

    audio_path = args.audio.expanduser().resolve()

    if not audio_path.is_file():
        parser.error(f"Audio file does not exist: {audio_path}")

    if audio_path.suffix.lower() not in SUPPORTED_EXTENSIONS:
        parser.error(
            "Unsupported file extension. Supported: "
            + ", ".join(sorted(SUPPORTED_EXTENSIONS))
        )

    compute_type = args.compute_type or (
        "float16" if args.device == "cuda" else "int8"
    )

    output_path = args.output or audio_path.with_suffix(".json")

    try:
        print(f"Loading model '{args.model}' on {args.device}...")
        print("First launch may download the model; this can take a while.")

        result = transcribe(
            audio_path, args.model, args.language, args.device, compute_type
        )

        output_path.parent.mkdir(parents=True, exist_ok=True)

        with output_path.open("w", encoding="utf-8") as file:
            json.dump(result, file, ensure_ascii=False, indent=2)

        print(f"Done. JSON saved to: {output_path}")
        print("\nRecognized text:\n")
        print(result["full_text"])

        return 0

    except Exception as exc:
        print(f"Transcription failed: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
