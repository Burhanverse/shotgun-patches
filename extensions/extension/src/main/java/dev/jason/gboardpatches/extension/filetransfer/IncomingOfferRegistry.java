package dev.jason.gboardpatches.extension.filetransfer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

public final class IncomingOfferRegistry {
    public static final long EXPIRY_MS = 120_000L;
    public static final int MAX_OFFERS = 200;
    private static final IncomingOfferRegistry INSTANCE = new IncomingOfferRegistry();

    public enum OfferState {
        PENDING,
        ACCEPTED,
        DECLINED,
        EXPIRED
    }

    public static final class FileInfo {
        public final String name;
        public final long size;

        public FileInfo(String name, long size) {
            this.name = name != null ? name : "file";
            this.size = Math.max(0L, size);
        }
    }

    public static final class IncomingOffer {
        public final String batchId;
        public final List<FileInfo> files;
        public final long totalSize;
        public final long createdAtMs;
        private volatile long lastActivityMs;
        private volatile OfferState state;
        private final Map<String, Integer> claimedSlots = new HashMap<>();
        private final Set<Integer> usedSlots = new HashSet<>();
        private final Map<String, Long> claimedLegacySizes = new HashMap<>();
        private final Map<String, String> claimedNames = new HashMap<>();
        private final Map<String, Long> claimedSizes = new HashMap<>();
        private long claimedLegacyBytes = 0L;

        public IncomingOffer(String batchId, List<FileInfo> files, long totalSize, long createdAtMs, OfferState initialState) {
            this.batchId = batchId != null ? batchId : "";
            this.files = files != null ? Collections.unmodifiableList(new ArrayList<>(files)) : Collections.emptyList();
            this.totalSize = totalSize;
            this.createdAtMs = createdAtMs;
            this.lastActivityMs = createdAtMs;
            this.state = initialState != null ? initialState : OfferState.PENDING;
        }

        public void touch(long nowMs) {
            if (nowMs > this.lastActivityMs) {
                this.lastActivityMs = nowMs;
            }
        }

        public long getLastActivityMs() {
            return lastActivityMs;
        }

        public OfferState getState(long nowMs) {
            if (state == OfferState.PENDING && (nowMs - createdAtMs > EXPIRY_MS)) {
                state = OfferState.EXPIRED;
            }
            return state;
        }

        public void setState(OfferState newState) {
            this.state = newState;
        }

        public synchronized boolean verifyAndClaim(String uploadId, String sanitizedName, long fileSize) {
            if (uploadId == null || uploadId.isBlank() || sanitizedName == null || fileSize < 0L) {
                return false;
            }
            String existingName = claimedNames.get(uploadId);
            Long existingSize = claimedSizes.get(uploadId);
            if (existingName != null && existingSize != null) {
                return existingName.equals(sanitizedName) && existingSize == fileSize;
            }
            if (!files.isEmpty()) {
                for (int i = 0; i < files.size(); i++) {
                    if (usedSlots.contains(i)) {
                        continue;
                    }
                    FileInfo slot = files.get(i);
                    String slotSanitized = FileUploadHandler.sanitizeFileName(slot.name);
                    if (slotSanitized.equals(sanitizedName) && slot.size == fileSize) {
                        usedSlots.add(i);
                        claimedSlots.put(uploadId, i);
                        claimedNames.put(uploadId, sanitizedName);
                        claimedSizes.put(uploadId, fileSize);
                        return true;
                    }
                }
                return false;
            }
            if (totalSize > 0L && (claimedLegacyBytes + fileSize < 0L || claimedLegacyBytes + fileSize > totalSize)) {
                return false;
            }
            claimedLegacyBytes += fileSize;
            claimedLegacySizes.put(uploadId, fileSize);
            claimedNames.put(uploadId, sanitizedName);
            claimedSizes.put(uploadId, fileSize);
            return true;
        }
    }

    private final Map<String, IncomingOffer> offers = new ConcurrentHashMap<>();

    public static IncomingOfferRegistry getInstance() {
        return INSTANCE;
    }

    public IncomingOfferRegistry() {
    }

    public void register(String batchId, List<FileInfo> files, long totalSize, boolean autoAccept) {
        if (batchId == null || batchId.isBlank()) {
            return;
        }
        if (offers.size() >= MAX_OFFERS) {
            cleanExpiredOffers(System.currentTimeMillis());
            if (offers.size() >= MAX_OFFERS) {
                Iterator<String> it = offers.keySet().iterator();
                if (it.hasNext()) {
                    offers.remove(it.next());
                }
            }
        }
        OfferState initial = autoAccept ? OfferState.ACCEPTED : OfferState.PENDING;
        offers.put(batchId, new IncomingOffer(batchId, files, totalSize, System.currentTimeMillis(), initial));
    }

    public IncomingOffer get(String batchId) {
        if (batchId == null || batchId.isBlank()) {
            return null;
        }
        IncomingOffer offer = offers.get(batchId);
        if (offer != null) {
            offer.getState(System.currentTimeMillis());
        }
        return offer;
    }

    public OfferState getState(String batchId) {
        IncomingOffer offer = get(batchId);
        if (offer == null) {
            return null;
        }
        return offer.getState(System.currentTimeMillis());
    }

    public boolean isAccepted(String batchId) {
        OfferState state = getState(batchId);
        return state == OfferState.ACCEPTED;
    }

    public boolean verifyAndClaimFile(String batchId, String uploadId, String sanitizedName, long fileSize) {
        IncomingOffer offer = get(batchId);
        if (offer == null || offer.getState(System.currentTimeMillis()) != OfferState.ACCEPTED) {
            return false;
        }
        return offer.verifyAndClaim(uploadId, sanitizedName, fileSize);
    }

    public boolean accept(String batchId) {
        IncomingOffer offer = get(batchId);
        if (offer == null) {
            return false;
        }
        long now = System.currentTimeMillis();
        OfferState state = offer.getState(now);
        if (state == OfferState.PENDING) {
            offer.setState(OfferState.ACCEPTED);
            offer.touch(now);
            return true;
        }
        if (state == OfferState.ACCEPTED) {
            offer.touch(now);
            return true;
        }
        return false;
    }

    public void touch(String batchId, long nowMs) {
        if (batchId == null || batchId.isBlank()) {
            return;
        }
        IncomingOffer offer = offers.get(batchId);
        if (offer != null) {
            offer.touch(nowMs);
        }
    }

    public boolean decline(String batchId) {
        IncomingOffer offer = get(batchId);
        if (offer == null) {
            return false;
        }
        OfferState state = offer.getState(System.currentTimeMillis());
        if (state == OfferState.PENDING) {
            offer.setState(OfferState.DECLINED);
            return true;
        }
        return state == OfferState.DECLINED;
    }

    public void cleanExpiredOffers(long nowMs) {
        cleanExpiredOffers(nowMs, id -> false);
    }

    public void cleanExpiredOffers(long nowMs, Predicate<String> hasActiveUpload) {
        Iterator<Map.Entry<String, IncomingOffer>> it = offers.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, IncomingOffer> entry = it.next();
            IncomingOffer offer = entry.getValue();
            OfferState state = offer.getState(nowMs);
            if ((state == OfferState.EXPIRED || state == OfferState.DECLINED)
                    && (nowMs - offer.createdAtMs > 10 * 60 * 1000L)) {
                it.remove();
            } else if (state == OfferState.ACCEPTED
                    && (nowMs - offer.lastActivityMs > 10 * 60 * 1000L)
                    && (hasActiveUpload == null || !hasActiveUpload.test(entry.getKey()))) {
                it.remove();
            }
        }
    }

    public int size() {
        return offers.size();
    }

    public void clear() {
        offers.clear();
    }
}

