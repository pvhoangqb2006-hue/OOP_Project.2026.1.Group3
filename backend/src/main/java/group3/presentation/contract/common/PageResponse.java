package group3.presentation.contract.common;

import java.util.List;

public record PageResponse<T>(List<T> items, String nextCursor) {}
