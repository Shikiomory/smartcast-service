
package com.sbertech.app.service;

import com.sbertech.app.entity.AudioContent;
import com.sbertech.app.entity.ContentStatus;
import com.sbertech.app.entity.Transcript;
import com.sbertech.app.repository.AudioContentRepository;
import com.sbertech.app.repository.TranscriptRepository;
import com.sbertech.core.dto.SubtitleDto;
import com.sbertech.core.dto.SummaryDto;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class SubtitleService {

    private final TranscriptRepository transcriptRepository;
    private final AudioContentRepository contentRepository;
    private final CurrentUserService currentUserService;
    private final JsonMapper jsonMapper;

    @Transactional(readOnly = true)
    public SubtitleDto getSubtitles(
            Long id,
            Authentication authentication
    ) {

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Необходима авторизация"
            );
        }

        AudioContent content = contentRepository.findById(id)
                .filter(material ->
                        material.getStatus() != ContentStatus.DELETED)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Материал не найден"
                ));

        // доступ к неопубликованным материалам
        if (content.getStatus() != ContentStatus.PUBLISHED) {

            String subject = currentUserService.getSubject(authentication);

            boolean isOwner = content.getAuthor()
                    .getKeycloakId()
                    .equals(subject);

            boolean isAdmin = currentUserService.isAdmin(authentication);
            boolean isModerator = currentUserService.isModerator(authentication);

            if (!isOwner && !isAdmin && !isModerator) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Нет доступа к субтитрам материала"
                );
            }
        }

        // получаем актуальную расшифровку из PostgreSQL
        Transcript transcript = transcriptRepository
                .findByContent_Id(id)
                .filter(value -> Objects.equals(
                        value.getSourceVersion(),
                        content.getMediaVersion()
                ))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Субтитры ещё не готовы"
                ));

        // преобразуем JSON в список слов
        SubtitleDto.Word[] wordsArray = jsonMapper.readValue(
                transcript.getSubtitlesJson(),
                SubtitleDto.Word[].class
        );

        List<SubtitleDto.Word> words = Arrays.asList(wordsArray);

        // ответ для Frontend
        return new SubtitleDto(
                content.getId(),
                transcript.getSourceVersion(),
                transcript.getLanguage(),
                transcript.getFullText(),
                words
        );
    }

    public SummaryDto getSummary(Long id) {
        return null;
    }
}
