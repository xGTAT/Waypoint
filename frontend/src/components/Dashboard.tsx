import React, { useEffect, useState } from 'react';
import { supabase } from '../supabaseClient';
import { LogOut, CalendarSync, MapPin, Clock } from 'lucide-react';
import { format, parseISO } from 'date-fns';

interface DashboardProps {
  session: any;
}

const Dashboard: React.FC<DashboardProps> = ({ session }) => {
  const [events, setEvents] = useState<any[]>([]);
  const [loading, setLoading] = useState(true);
  const [syncing, setSyncing] = useState(false);

  const fetchEvents = async () => {
    setLoading(true);
    const { data, error } = await supabase
      .from('calendar_events')
      .select('*')
      .eq('user_id', session.user.id)
      .order('start_time', { ascending: true });

    if (error) {
      console.error('Error fetching events:', error);
    } else {
      setEvents(data || []);
    }
    setLoading(false);
  };

  useEffect(() => {
    fetchEvents();
  }, [session]);

  const handleSync = async () => {
    setSyncing(true);
    try {
      // Get the provider token from the session if available, 
      // otherwise this assumes the backend handles the Google OAuth refresh token exchange
      const providerToken = session?.provider_refresh_token || session?.provider_token;
      
      if (providerToken) {
        // In a full implementation, you'd send this to your FastAPI backend
        // to securely store the refresh token
        await fetch('http://localhost:8000/auth/save-google-token', {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            'Authorization': `Bearer ${session.access_token}`
          },
          body: JSON.stringify({ provider_refresh_token: providerToken })
        }).catch(err => console.log("Backend not running or CORS issue", err));
      }

      // Trigger the backend sync
      await fetch('http://localhost:8000/calendar/sync', {
        method: 'POST',
        headers: {
          'Authorization': `Bearer ${session.access_token}`
        }
      }).catch(err => console.log("Backend not running or CORS issue", err));
      
      await fetchEvents();
    } catch (error) {
      console.error('Sync failed', error);
    }
    setSyncing(false);
  };

  const handleLogout = async () => {
    await supabase.auth.signOut();
  };

  return (
    <div className="container">
      <header className="dashboard-header">
        <div>
          <h1 className="dashboard-title">Your Schedule</h1>
          <p style={{ color: 'var(--text-muted)' }}>Welcome, {session.user.email}</p>
        </div>
        <div style={{ display: 'flex', gap: '10px' }}>
          <button 
            className="btn-primary" 
            onClick={handleSync} 
            disabled={syncing}
            style={{ background: 'var(--surface)', border: '1px solid var(--surface-border)' }}
          >
            <CalendarSync size={18} className={syncing ? 'animate-spin' : ''} />
            {syncing ? 'Syncing...' : 'Sync Calendar'}
          </button>
          <button className="btn-primary" onClick={handleLogout} style={{ background: 'var(--error)' }}>
            <LogOut size={18} />
            Logout
          </button>
        </div>
      </header>

      {loading ? (
        <div className="empty-state">Loading your events...</div>
      ) : events.length === 0 ? (
        <div className="glass-panel empty-state">
          <h3>No events found</h3>
          <p>Click "Sync Calendar" to pull your upcoming events from Google.</p>
        </div>
      ) : (
        <div className="events-grid">
          {events.map((event) => (
            <div key={event.id} className="glass-panel event-card">
              <h3 className="event-title">{event.title || 'Busy'}</h3>
              
              <div className="event-time">
                <Clock size={14} />
                {format(parseISO(event.start_time), 'h:mm a')} - {format(parseISO(event.end_time), 'h:mm a')}
              </div>
              
              {event.location_name && (
                <div className="event-location">
                  <MapPin size={14} />
                  <span style={{ whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>
                    {event.location_name}
                  </span>
                </div>
              )}
            </div>
          ))}
        </div>
      )}
    </div>
  );
};

export default Dashboard;
