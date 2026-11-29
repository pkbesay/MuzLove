package com.muzlove.backend;

import java.util.ArrayList;
import java.util.List;

public class SyncRequest {
    public String name;
    public String username;
    public long profileUpdatedAt;
    public List<SyncLike> likes = new ArrayList<>();
    public List<SyncPlaylist> playlists = new ArrayList<>();

    public SyncRequest() {
    }
}
