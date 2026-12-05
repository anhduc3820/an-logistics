package vn.anlogistics.tms.execution.application;

import java.util.Set;
import vn.anlogistics.tms.execution.domain.DriverEventBatchEngine;

/** Điểm mở rộng cho từng loại sự kiện tài xế (P07: SHIFT_ENDED, LOCATION_SAMPLES; P09+: TRIP_*, STOP_*, TASK_*). */
public interface DriverEventHandler {

    Set<String> supportedTypes();

    DriverEventBatchEngine.HandlerDecision handle(DriverEventContext ctx);
}
