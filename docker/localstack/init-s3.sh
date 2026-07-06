#!/bin/bash
set -e
echo "Initialising LocalStack S3 buckets..."
awslocal s3 mb s3://xebia-lms-learning-local --region ap-south-1
awslocal s3api put-bucket-versioning \
  --bucket xebia-lms-learning-local \
  --versioning-configuration Status=Enabled
echo "S3 buckets ready."
