
import json
import os
from pathlib import Path
from tempfile import TemporaryDirectory

from confluent_kafka import Consumer, Producer

from storage import download_audio
from transcribe import transcribe, SUPPORTED_EXTENSIONS


BOOTSTRAP_SERVERS = os.getenv("KAFKA_BOOTSTRAP_SERVERS", "kafka:9092")
REQUEST_TOPIC = os.getenv("KAFKA_REQUEST_TOPIC", "transcription.requests")
RESULT_TOPIC = os.getenv("KAFKA_RESULT_TOPIC", "transcription.results")
GROUP_ID = os.getenv("KAFKA_GROUP_ID", "transcription-worker")

MODEL_SIZE = os.getenv("WHISPER_MODEL", "small")
DEVICE = os.getenv("WHISPER_DEVICE", "cpu")
COMPUTE_TYPE = os.getenv("WHISPER_COMPUTE_TYPE", "int8")


def process_task(task: dict) -> dict:
    bucket = task["bucket"]
    object_key = task["object_key"]
    extension = Path(object_key).suffix.lower()

    if extension not in SUPPORTED_EXTENSIONS:
        raise ValueError(f"Unsupported audio format: {extension}")

    with TemporaryDirectory(prefix="smartcast-") as temp_dir:
        audio_path = Path(temp_dir) / f"audio{extension}"

        print(f"Downloading: {bucket}/{object_key}", flush=True)

        download_audio(bucket, object_key, audio_path)

        print(f"Downloaded: {audio_path.stat().st_size} bytes", flush=True)

        result = transcribe(
            audio_path=audio_path,
            model_size=MODEL_SIZE,
            language=task.get("language"),
            device=DEVICE,
            compute_type=COMPUTE_TYPE,
        )

    return {
        "job_id": task["job_id"],
        "material_id": task["material_id"],
        "source_version": task["source_version"],
        "status": "SUCCESS",
        "transcript": result,
    }


def send_result(producer: Producer, result: dict):
    errors = []

    def delivery_report(error, message):
        if error is not None:
            errors.append(error)

    producer.produce(
        RESULT_TOPIC,
        key=str(result.get("job_id")),
        value=json.dumps(result, ensure_ascii=False).encode("utf-8"),
        on_delivery=delivery_report,
    )

    if producer.flush(30) != 0 or errors:
        raise RuntimeError(f"Result delivery failed: {errors}")


def main():
    consumer = Consumer({
        "bootstrap.servers": BOOTSTRAP_SERVERS,
        "group.id": GROUP_ID,
        "auto.offset.reset": "earliest",
        "enable.auto.commit": False,
        "max.poll.interval.ms": 3600000,
    })

    producer = Producer({
        "bootstrap.servers": BOOTSTRAP_SERVERS,
        "enable.idempotence": True,
    })

    consumer.subscribe([REQUEST_TOPIC])

    print("Transcription worker started", flush=True)

    try:
        while True:
            message = consumer.poll(1.0)

            if message is None:
                continue

            if message.error():
                print(f"Kafka error: {message.error()}", flush=True)
                continue

            task = {}

            try:
                decoded = json.loads(message.value().decode("utf-8"))

                if not isinstance(decoded, dict):
                    raise ValueError("Invalid task format")

                task = decoded

                print(f"Processing job: {task['job_id']}", flush=True)

                result = process_task(task)

            except Exception as exc:
                print(f"Processing error: {exc}", flush=True)

                result = {
                    "job_id": task.get("job_id"),
                    "material_id": task.get("material_id"),
                    "source_version": task.get("source_version"),
                    "status": "FAILED",
                    "error": str(exc),
                }

            send_result(producer, result)
            consumer.commit(message=message, asynchronous=False)

            print(
                f"Job {result['job_id']}: {result['status']}",
                flush=True,
            )

    except KeyboardInterrupt:
        print("Worker stopped", flush=True)

    finally:
        consumer.close()


if __name__ == "__main__":
    main()
