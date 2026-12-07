/**
 * Copyright (C) 2015 Envidatec GmbH <info@envidatec.com>
 * <p>
 * This file is part of JECommons.
 * <p>
 * JECommons is free software: you can redistribute it and/or modify it under
 * the terms of the GNU General Public License as published by the Free Software
 * Foundation in version 3.
 * <p>
 * JECommons is distributed in the hope that it will be useful, but WITHOUT ANY
 * WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR
 * A PARTICULAR PURPOSE. See the GNU General Public License for more details.
 * <p>
 * You should have received a copy of the GNU General Public License along with
 * JECommons. If not, see <http://www.gnu.org/licenses/>.
 * <p>
 * JECommons is part of the OpenJEVis project, further project information are
 * published at <http://www.OpenJEVis.org/>.
 */
package org.jevis.commons.driver;

import org.jevis.api.JEVisObject;

/**
 * Central registry of JEVis class names and attribute names used by the JEDataCollector framework.
 *
 * <p>The hierarchy mirrors the JEVis object tree:
 * <ul>
 *   <li>{@link JEDataCollector} – the top-level service object; holds global settings such as
 *       maximum thread count and timeout.</li>
 *   <li>{@link DataSourceDriverDirectory}, {@link ParserDriverDirectory}, etc. – container objects
 *       that hold {@link Driver} child objects, each describing one loadable driver JAR.</li>
 *   <li>{@link DataSource} – base type for all data-source objects (e.g. "FTP Server",
 *       "HTTP Server"); defines common scheduling attributes like {@code Cycle Time} and
 *       {@code Last Run}.</li>
 *   <li>{@link Channel} – leaf objects under a data source that describe individual data points
 *       to be collected.</li>
 * </ul>
 *
 * <p>String constants defined here must match the JEVis class/attribute names stored in the
 * database schema (see {@code var/classes/DataCollector/} JSON definitions).
 *
 * @author bf
 */
public interface DataCollectorTypes {

    interface DataSourceDriverDirectory {

        String NAME = "Data Source Driver Directory";
    }

    interface ParserDriverDirectory {

        String NAME = "Parser Driver Directory";
    }

    interface ConverterDriverDirectory {

        String NAME = "Converter Driver Directory";
    }

    interface ImporterDriverDirectory {

        String NAME = "Importer Driver Directory";
    }

    interface ChannelDirectory {

        String NAME = "Channel Directory";

        String DATE_TIME_Path = "Date Time Path";

        interface SOAPChannelDirectory extends ChannelDirectory {

            String NAME = "SOAP Channel Directory";
        }

        interface FTPChannelDirectory extends ChannelDirectory {

            String NAME = "FTP Channel Directory";
        }

        interface sFTPChannelDirectory extends ChannelDirectory {

            String NAME = "sFTP Channel Directory";
        }

        interface JEVisChannelDirectory extends ChannelDirectory {
            String NAME = "JEVis Channel Directory";
        }

        interface RevolutionPiChannelDirectory extends ChannelDirectory {
            String NAME = "Revolution PI Channel Directory";
        }

        interface JSONChannelDirectory extends ChannelDirectory {
            String NAME = "JSON Data Point Directory";
        }

        interface MSCONShannelDirectory extends ChannelDirectory {
            String NAME = "MSCONS Data Point Directory";
        }


        interface DWDChannelDirectory extends ChannelDirectory {
            String NAME = "DWD Channel Directory";
        }
    }

    interface JEDataCollector {

        String NAME = "JEDataCollector";
        String MAX_NUMBER_THREADS = "Max Number Threads";
        String DATA_SOURCE_TIMEOUT = "Data Source Timeout";
        String ENABLE = "Enable";
    }

    interface Driver {

        String NAME = "Driver";
        String SOURCE_FILE = "Source File";
        String MAIN_CLASS = "Main Class";
        String JEVIS_CLASS = "JEVis Class";
        String ENABLED = "Enabled";

        interface DataSourceDriver extends Driver {

            String NAME = "Data Source Driver";
        }

        interface ParserDriver extends Driver {

            String NAME = "Parser Driver";
        }

        interface ConverterDriver extends Driver {

            String NAME = "Converter Driver";
        }

        interface ImporterDriver extends Driver {

            String NAME = "Importer Driver";
        }
    }

    interface Parser {

        String NAME = "Parser";
        String CHARSET = "Charset";
    }

    interface Converter {

        String NAME = "Converter";
    }

    interface DataSource {

        String NAME = "Data Source";
        String TIMEZONE = "Timezone";
        String DELETE_ON_SUCCESS = "Delete File on successful parsing";
        String ENABLE = "Enabled";
        String OVERWRITE = "Overwrite";
        String MANUAL_TRIGGER = "Manual Trigger";
        String MAX_THREAD_TIME = "Max thread time";
        String LAST_RUN = "Last Run";
        String CYCLE_TIME = "Cycle Time";
        String VPN_CONNECTION = "VPN Connection";

        interface DataServer extends DataSource {

            String NAME = "Data Server";
            String CONNECTION_TIMEOUT = "Connection Timeout";
            String READ_TIMEOUT = "Read Timeout";
            String HOST = "Host";
            String PORT = "Port";

            interface FTP extends DataServer {

                String NAME = "FTP Server";
                String PASSWORD = "Password";
                String SSL = "SSL";
                String USER = "User";
            }

            interface sFTP extends DataServer {

                String NAME = "sFTP Server";
                String PASSWORD = "Password";
                String SSL = "SSL";
                String USER = "User";
                String SSH_PRIVATE_KEY = "SSH Private Key";
            }

            interface SOAP extends DataServer {

                String NAME = "SOAP Server";
                String PASSWORD = "Password";
                String SSL = "SSL";
                String USER = "User";
            }

            interface OPCUA extends DataServer {

                String PASSWORD = "Password";
                String USER = "User";
                String PROTOCOL = "Protocol";
            }

            interface JEVisServer extends DataServer {
                String NAME = "JEVis Server";
                String USER = "User";
                String PASSWORD = "Password";
                String SSL = "SSL";
            }

            interface RevolutionPiServer extends DataServer {
                String NAME = "JEVis Server";
                String USER = "User";
                String PASSWORD = "Password";
                String SSL = "SSL";
            }

            interface DWDServer extends DataServer {
                String NAME = "DWD Server";
            }

            interface HTTP extends DataServer {
                String AUTHENTICATION = "Authentication";
                String TRUST_ALL_CERTIFICATES = "Trust All Certificates";
            }

        }
    }

    interface VpnConnection {

        String NAME = "VPN Connection";
        String ENABLED = "Enabled";
        String PROFILE = "Profile";
        String USER = "User";
        String PASSWORD = "Password";
        String CONNECT_TIMEOUT = "Connect Timeout";
        String MAX_RETRIES = "Max Retries";
        String RETRY_DELAY = "Retry Delay";
        String CHECK_HOST = "Check Host";
        String CHECK_PORT = "Check Port";
        String IDLE_TIMEOUT = "Idle Timeout";
        String MAX_SESSION_TIME = "Max Session Time";
        String NOTIFY_ON_CONNECT_ERROR = "Notify On Connect Error";
        String LAST_CONNECT = "Last Connect";
        String LAST_ERROR = "Last Error";
        String BYTES_IN = "Bytes In";
        String BYTES_OUT = "Bytes Out";
    }

    interface Channel {

        String NAME = "Channel";
        String LAST_READOUT = "Last Readout";
        String MAX_READOUT = "Max Readout";
        String READOUT_OFFSET = "Readout Offset";
        String GET_REQUEST_BODY = "Get Request Body";

        interface FTPChannel extends Channel {

            String NAME = "FTP Channel";
            String PATH = "Path";
        }

        interface sFTPChannel extends Channel {

            String NAME = "sFTP Channel";
            String PATH = "Path";
        }

        interface SOAPChannel extends Channel {

            String NAME = "SOAP Channel";
            String TEMPLATE = "Template";
            String PATH = "Path";
        }

        interface DWDChannel extends Channel {
            String NAME = "DWD Channel";
            String ID = "Id";
            String ATTRIBUTE = "Attribute";
            String AGGREGATION = "Aggregation";
            String DATA_NAME = "Data Name";
            String TARGET = "Target";
            String LAST_READOUT = "Last Readout";
        }

        interface JEVisChannel extends Channel {
            String NAME = "JEVis Channel";
            String SOURCEID = "Source Id";
            String SOURCEATTRIBUTE = "Source Attribute";
            String TARGETID = "Target Id";


        }

        interface RevolutionPiChannel extends Channel {
            String NAME = "Revolution PI Channel";
            String SOURCEID = "Source Id";
            String SOURCEATTRIBUTE = "Source Attribute";
            String TARGETID = "Target Id";
            String STATUS = "Status Log";
        }

        interface JSONChannel extends Channel {
            String NAME = "JSON Data Point";
            String VALUE_FORMAT = "Value Format";
            String DATA_POINT_PATH = "Data Point Path";
            String TARGETID = "Target";
            String STATUS = "Status Log";

            String REGEX = "Regex Value";
            String STATUS_PATH = "Status Path";
            String STAUS_VALUE_OK = "Status Value OK";
            String DATE_TIME_PATH = "Date Time Path";
            String DATE_TIME_FORMAT = "Date Time Format";
            String RECORD_MAPPING = "Record Mapping";
        }

        interface MSCONSChannel extends Channel {
            String NAME = "MSCONS Data Point";
            String TARGETID = "Target";

            String MESSLIKATION = "Messlukation";
        }


    }

    interface Importer {

        String NAME = "Importer";
    }

    interface DataPointDirectory {

        String NAME = "Data Point Directory";
    }

    interface DataPoint {

        String NAME = "Data Point";

        void setDataPointObject(JEVisObject dp);
    }

}
