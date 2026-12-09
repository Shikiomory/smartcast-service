
package com.sbertech.app.service;

import com.sbertech.app.entity.AudioContent;
import com.sbertech.app.entity.MediaAsset;
import com.sbertech.app.entity.ProcessingJob;
import com.sbertech.app.entity.ProcessingJobStatus;
import com.sbertech.app.entity.ProcessingJobType;
import com.sbertech.app.repository.ProcessingJobRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class TranscriptionJobService {

    private static final String REQUEST_TOPIC = "transcription.requests";

    private final ProcessingJobRepository jobRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final JsonMapper jsonMapper;

    @Transactional(propagation = Propagation.MANDATORY)
    public void createJob(AudioContent content) {

        MediaAsset audio = content.getSourceAudio();

        ProcessingJob job = new ProcessingJob();
        job.setContent(content);
        job.setSourceVersion(content.getMediaVersion());
        job.setType(ProcessingJobType.TRANSCRIBE);
        job.setStatus(ProcessingJobStatus.PENDING);
        job.setAttempts(0);

        jobRepository.saveAndFlush(job);

        Long jobId = job.getId();

        String message = jsonMapper.writeValueAsString(Map.of(
                "job_id", jobId,
                "material_id", content.getId(),
                "source_version", content.getMediaVersion(),
                "bucket", audio.getBucket(),
                "object_key", audio.getObjectKey()
        ));

        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        sendJob(jobId, message);
                    }
                }
        );
    }

    private void sendJob(Long jobId, String message) {
        try {
            kafkaTemplate.send(
                    REQUEST_TOPIC,
                    jobId.toString(),
                    message
            ).whenComplete((result, error) -> {
                if (error != null) {
                    log.error("Failed to send transcription job {}", jobId, error);
                } else {
                    log.info("Transcription job {} sent to Kafka", jobId);
                }
            });
        } catch (Exception exception) {
            log.error("Failed to send transcription job {}", jobId, exception);
        }
    }
}
