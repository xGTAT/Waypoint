import React from 'react';
import { supabase } from '../supabaseClient';
import { LogIn } from 'lucide-react';

const Login: React.FC = () => {
  const handleGoogleLogin = async () => {
    const { error } = await supabase.auth.signInWithOAuth({
      provider: 'google',
      options: {
        scopes: 'https://www.googleapis.com/auth/calendar.readonly',
        redirectTo: window.location.origin
      }
    });
    
    if (error) {
      console.error('Error logging in:', error.message);
      alert('Error logging in!');
    }
  };

  return (
    <div className="auth-container">
      <div className="glass-panel auth-card">
        <h1 className="auth-title">Waypoint</h1>
        <p className="auth-subtitle">Smart Dispatcher & Scheduling</p>
        
        <button className="btn-primary google-btn" onClick={handleGoogleLogin}>
          <svg width="24" height="24" viewBox="0 0 24 24" fill="none" xmlns="http://www.w3.org/2000/svg">
            <path d="M22.56 12.25C22.56 11.47 22.49 10.72 22.36 10H12V14.26H17.92C17.66 15.63 16.88 16.79 15.71 17.57V20.34H19.28C21.36 18.42 22.56 15.6 22.56 12.25Z" fill="#4285F4"/>
            <path d="M12 23C14.97 23 17.46 22.02 19.28 20.34L15.71 17.57C14.73 18.23 13.47 18.63 12 18.63C9.16 18.63 6.76 16.71 5.88 14.14H2.21V16.99C4.01 20.57 7.7 23 12 23Z" fill="#34A853"/>
            <path d="M5.88 14.14C5.65 13.47 5.52 12.75 5.52 12C5.52 11.25 5.65 10.53 5.88 9.86V7.01H2.21C1.47 8.49 1 10.19 1 12C1 13.81 1.47 15.51 2.21 16.99L5.88 14.14Z" fill="#FBBC05"/>
            <path d="M12 5.38C13.62 5.38 15.07 5.94 16.22 7.03L19.36 3.89C17.46 2.13 14.97 1 12 1C7.7 1 4.01 3.43 2.21 7.01L5.88 9.86C6.76 7.29 9.16 5.38 12 5.38Z" fill="#EA4335"/>
          </svg>
          Continue with Google
        </button>
      </div>
    </div>
  );
};

export default Login;
