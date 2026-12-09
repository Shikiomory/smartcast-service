
import os
from pathlib import Path

import boto3
from botocore.config import Config


def create_s3_client():
    return boto3.client(
        "s3",
        endpoint_url=os.getenv("S3_ENDPOINT", "http://rustfs:9000"),
        aws_access_key_id=os.environ["S3_ACCESS_KEY"],
        aws_secret_access_key=os.environ["S3_SECRET_KEY"],
        region_name=os.getenv("S3_REGION", "us-east-1"),
        config=Config(
            signature_version="s3v4",
            s3={"addressing_style": "path"},
        ),
    )


def download_audio(bucket: str, object_key: str, destination: Path) -> Path:
    client = create_s3_client()

    destination.parent.mkdir(parents=True, exist_ok=True)

    client.download_file(
        bucket,
        object_key,
        str(destination),
    )

    return destination
