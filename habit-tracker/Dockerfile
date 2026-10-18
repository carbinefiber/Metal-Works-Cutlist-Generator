FROM python:3.12-slim
ENV TZ=Pacific/Honolulu
RUN pip install flask flask-cors
WORKDIR /app
COPY app.py .
COPY index.html .
RUN mkdir -p /data
EXPOSE 5000
CMD ["python", "app.py"]