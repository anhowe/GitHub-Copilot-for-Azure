REM Set AWS_ACCESS_KEY_ID and AWS_SECRET_ACCESS_KEY for your S3 endpoint before running.
@echo off
set "PATH1=bin\Debug\net10.0\DeleteBucketsWithPrefix.exe"
set "PATH2=bin\x64\Debug\net10.0\DeleteBucketsWithPrefix.exe"

IF EXIST "%PATH1%" (
    "%PATH1%" %1
) ELSE IF EXIST "%PATH2%" (
    "%PATH2%" %1
) ELSE (
    echo Error: Could not find the executable. Did you build the project?
    exit /b 1
)
