package com.sbertech.app.controller;

import com.sbertech.app.service.PlaylistService;
import com.sbertech.core.dto.PublicPlaylistDto;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/rest-api/public/playlists")
@RequiredArgsConstructor
public class PublicPlaylistController {
    private final PlaylistService playlistService;

    @GetMapping
    public List<PublicPlaylistDto> list() {
        return playlistService.listPublic();
    }
}
