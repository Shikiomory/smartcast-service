
package com.sbertech.app.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.sbertech.app.entity.AudioContent;
import com.sbertech.app.entity.ContentStatus;
import com.sbertech.app.entity.ProcessingJob;
import com.sbertech.app.entity.ProcessingJobStatus;
import com.sbertech.app.entity.ProcessingJobType;
import com.sbertech.app.entity.Transcript;
import com.sbertech.app.repository.AudioContentRepository;
import com.sbertech.app.repository.ProcessingJobRepository;
import com.sbertech.app.repository.TranscriptRepository;
import com.sbertech.core.dto.StatusDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
@Slf4j
public class TranscriptionResultService {

    private final ProcessingJobRepository jobRepository;
    private final TranscriptRepository transcriptRepository;
    private final AudioContentRepository contentRepository;
    private final JsonMapper jsonMapper;
    private final SimpMessagingTemplate messagingTemplate;

    @KafkaListener(
            topics = "transcription.results",
            groupId = "transcription-backend",
            properties = {
                    "auto.offset.reset=earliest",
                    "enable.auto.commit=false",
                    "key.deserializer=org.apache.kafka.common.serialization.StringDeserializer",
                    "value.deserializer=org.apache.kafka.common.serialization.StringDeserializer"
            }
    )
    @Transactional
    public void handleResult(String message) {

        Result result = jsonMapper.readValue(message, Result.class);

        if (result.job_id() == null) {
            log.warn("Received transcription result without job ID");
            return;
        }

        ProcessingJob job = jobRepository
                .findById(result.job_id())
                .orElse(null);

        if (job == null) {
            log.warn("Transcription job {} not found", result.job_id());
            return;
        }

        if (job.getType() != ProcessingJobType.TRANSCRIBE) {
            log.warn("Invalid job type for job {}", job.getId());
            return;
        }

        if (job.getStatus() == ProcessingJobStatus.COMPLETED
                || job.getStatus() == ProcessingJobStatus.FAILED) {
            log.info("Job {} already processed", job.getId());
            return;
        }

        AudioContent content = contentRepository
                .findByIdForUpdate(job.getContent().getId())
                .orElseThrow(() -> new IllegalStateException(
                        "material not found: " + job.getId()
                ));

        if (!Objects.equals(content.getId(), result.material_id())
                || !Objects.equals(job.getSourceVersion(), result.source_version())) {

            log.warn("Invalid result identifiers for job {}", job.getId());
            return;
        }

        if (!Objects.equals(content.getMediaVersion(), result.source_version())) {

            job.setStatus(ProcessingJobStatus.FAILED);
            job.setErrorMessage("Outdated audio version");

            jobRepository.save(job);

            log.warn("Outdated result for job {}", job.getId());
            return;
        }

        if (content.getStatus() == ContentStatus.DELETED) {
            job.setStatus(ProcessingJobStatus.FAILED);
            job.setErrorMessage("Material deleted");

            jobRepository.save(job);

            log.info("Ignoring transcription result for deleted material {}",
                    content.getId());

            return;
        }

        job.setAttempts(job.getAttempts() + 1);

        if ("FAILED".equals(result.status())) {

            job.setStatus(ProcessingJobStatus.FAILED);
            job.setErrorMessage(
                    result.error() != null
                            ? result.error()
                            : "Transcription failed"
            );

            if (content.getStatus() == ContentStatus.PROCESSING) {
                content.setStatus(ContentStatus.PROCESSING_ERROR);
            }

            jobRepository.save(job);
            notifyAuthor(content);

            log.error("Transcription job {} failed: {}",
                    job.getId(), result.error());

            return;
        }

        if (!"SUCCESS".equals(result.status())
                || result.transcript() == null) {

            throw new IllegalArgumentException(
                    "Invalid transcription result for job " + job.getId()
            );
        }

        TranscriptData data = result.transcript();

        if (data.full_text() == null || data.words() == null) {
            throw new IllegalArgumentException(
                    "Incomplete transcript for job " + job.getId()
            );
        }

        Transcript transcript = transcriptRepository
                .findByContent_Id(content.getId())
                .orElseGet(Transcript::new);

        transcript.setContent(content);
        transcript.setSourceVersion(result.source_version());
        transcript.setLanguage(data.language());
        transcript.setFullText(data.full_text());

        transcript.setSubtitlesJson(
                jsonMapper.writeValueAsString(data.words())
        );

        transcriptRepository.save(transcript);

        if (data.duration() != null
                && Double.isFinite(data.duration())
                && data.duration() >= 0) {

            content.setDurationMs(
                    Math.round(data.duration() * 1000)
            );
        }

        if (content.getStatus() == ContentStatus.PROCESSING) {
            content.setStatus(ContentStatus.PENDING_MODERATION);
        }

        job.setStatus(ProcessingJobStatus.COMPLETED);
        job.setErrorMessage(null);

        jobRepository.save(job);
        notifyAuthor(content);

        log.info(
                "Transcription saved: job={}, material={}, words={}",
                job.getId(),
                content.getId(),
                data.words().size()
        );
    }

    private void notifyAuthor(AudioContent content) {
        String authorKeycloakId = content.getAuthor().getKeycloakId();
        StatusDto event = new StatusDto(
                content.getId(),
                content.getStatus().name()
        );

        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        messagingTemplate.convertAndSendToUser(
                                authorKeycloakId,
                                "/queue/materials",
                                event
                        );
                    }
                }
        );
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Result(
            Long job_id,
            Long material_id,
            Integer source_version,
            String status,
            TranscriptData transcript,
            String error
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TranscriptData(
            String language,
            Double duration,
            String full_text,
            List<Word> words
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Word(
            String word,
            Double start,
            Double end,
            Double probability
    ) {}
}
