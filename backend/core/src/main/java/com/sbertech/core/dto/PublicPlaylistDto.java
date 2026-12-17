package com.sbertech.core.dto;

import java.util.List;

public record PublicPlaylistDto(Long id, String name, String ownerName, List<MaterialDto> items) {
}
