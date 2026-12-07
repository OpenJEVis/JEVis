/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package org.jevis.httpdatasource;

import org.jevis.api.JEVisObject;
import org.joda.time.DateTime;

/**
 * @author broder
 */
public class Channel {
    private String _path;
    private DateTime _lastReadout;
    private JEVisObject channelObject;
    private DateTime nextReadout;
    private Long maxReadoutSeconds;
    private String getRequestBody;

    public String getPath() {
        return _path;
    }

    public void setPath(String _path) {
        this._path = _path;
    }

    public DateTime getLastReadout() {
        return _lastReadout;
    }

    public void setLastReadout(DateTime _lastReadout) {
        this._lastReadout = _lastReadout;
    }

    public JEVisObject getChannelObject() {
        return channelObject;
    }

    public void setChannelObject(JEVisObject channelObject) {
        this.channelObject = channelObject;
    }

    public DateTime getNextReadout() {
        return nextReadout;
    }

    public void setNextReadout(DateTime nextReadout) {
        this.nextReadout = nextReadout;
    }

    public Long getMaxReadoutSeconds() {
        return maxReadoutSeconds;
    }

    public void setMaxReadoutSeconds(Long maxReadoutSeconds) {
        this.maxReadoutSeconds = maxReadoutSeconds;
    }

    public String getGetRequestBody() {
        return getRequestBody;
    }

    public void setGetRequestBody(String getRequestBody) {
        this.getRequestBody = getRequestBody;
    }
}
