package bridge360.application.port;

import bridge360.domain.ChecklistItem;

import java.util.List;

public interface RelocationRepository {
    void createChecklist(long applicationId, List<String> itemNames);

    List<ChecklistItem> findItems(long applicationId);

    boolean markCompleted(long applicationId, String itemName);
}
