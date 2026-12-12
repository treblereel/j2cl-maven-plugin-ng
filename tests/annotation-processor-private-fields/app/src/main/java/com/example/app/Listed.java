package com.example.app;

import com.example.model.Model;
import org.gwtproject.event.shared.SimpleEventBus;

/** Model comes from another reactor module, SimpleEventBus from a jar dependency (gwt-event). */
@ListFields({Model.class, SimpleEventBus.class})
public interface Listed {
}
